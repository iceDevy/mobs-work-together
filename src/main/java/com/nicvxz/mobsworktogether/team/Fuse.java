package com.nicvxz.mobsworktogether.team;

import com.nicvxz.mobsworktogether.Config;
import com.nicvxz.mobsworktogether.play.PlayType;
import java.util.List;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.monster.Creeper;
import net.minecraft.world.phys.Vec3;

public final class Fuse {
    private static final int WARNING = 24;

    private Fuse() {}

    public static double blast(Creeper c) {
        return c.isPowered() ? 13 : 7;
    }

    public static boolean mustWait(Creeper c) {
        if (!Config.enabled || !Config.on(PlayType.ONE_BY_ONE) || c.isIgnited()) {
            return false;
        }
        LivingEntity target = c.getTarget();
        boolean lit = c.getSwellDir() > 0;
        if (!lit && (target == null || c.distanceToSqr(target) >= 9)) {
            return false;
        }
        List<Creeper> others = c.level().getEntitiesOfClass(Creeper.class, c.getBoundingBox().inflate(13, 6, 13),
                o -> o != c && o.isAlive() && o.distanceToSqr(c) < Math.pow(Math.max(blast(c), blast(o)), 2));
        if (others.isEmpty()) {
            return false;
        }
        for (Creeper o : others) {
            if (Team.isLit(o) && (o.isIgnited() || !lit || o.getSwelling(1) > c.getSwelling(1) || o.getSwelling(1) == c.getSwelling(1) && o.getId() < c.getId())) {
                return true;
            }
        }
        Member m = Member.of(c);
        if (lit || m == null || m.play != null) {
            return false;
        }
        long now = m.team.now();
        if (now > m.fuseAt + 80) {
            m.fuseAt = now + WARNING;
        }
        if (now >= m.fuseAt) {
            return false;
        }
        boolean close = false;
        for (Creeper o : others) {
            Member friend = Member.of(o);
            if (friend != null && friend.play == null && !o.isPassenger()) {
                close = true;
                sendAway(friend, c);
            }
        }
        return close;
    }

    static void sendAway(Member m, Creeper from) {
        long now = m.team.now();
        if (now < m.fleesUntil) {
            return;
        }
        Vec3 away = m.mob.position().subtract(from.position()).multiply(1, 0, 1);
        away = away.lengthSqr() < 0.01 ? new Vec3(1, 0, 0) : away.normalize();
        m.fleesUntil = now + 20;
        m.order(from.position().add(away.scale(blast(from) + 3)), 1.6, 1, 34);
    }
}
