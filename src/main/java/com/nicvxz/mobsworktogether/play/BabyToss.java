package com.nicvxz.mobsworktogether.play;

import com.nicvxz.mobsworktogether.Compat;
import com.nicvxz.mobsworktogether.team.Member;
import com.nicvxz.mobsworktogether.team.Role;
import com.nicvxz.mobsworktogether.team.Team;
import com.nicvxz.mobsworktogether.team.Voice;
import java.util.List;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

public final class BabyToss extends Play {
    private final Member thrower;
    private final Member small;
    private int windUp = -1;
    private int flying = -1;

    private BabyToss(Team team, Member thrower, Member small) {
        super(PlayType.BABY_TOSS, team);
        this.thrower = thrower;
        this.small = small;
        this.maxAge = 170;
        this.enlist(thrower);
        this.enlist(small);
    }

    static Play plan(Team team) {
        if (!team.isVisible()) {
            return null;
        }
        List<Member> small = team.free(m -> Role.isSmall(m.mob) && Team.obeys(m.mob) && m.mob.onGround() && m.distanceTo(team.player) < 22);
        boolean heavy = small.isEmpty();
        if (heavy) {
            if (team.level.getRandom().nextInt(3) > 0) {
                return null;
            }
            small = team.free(m -> Role.isShoulders(m.mob) && Team.obeys(m.mob) && m.mob.onGround() && m.distanceTo(team.player) > 4 && m.distanceTo(team.player) < 14);
        }
        for (Member t : team.free(m -> Role.isShoulders(m.mob) && Team.obeys(m.mob) && m.mob.onGround() && m.sees(team.player)
                && m.distanceTo(team.player) > 5 && m.distanceTo(team.player) < (heavy ? 10 : 15))) {
            for (Member s : small) {
                if (s != t && s.mob.distanceToSqr(t.mob) < 9 * 9 && s.sees(t.mob)) {
                    return new BabyToss(team, t, s);
                }
            }
        }
        return null;
    }

    @Override
    protected void tick() {
        if (this.flying >= 0) {
            this.fly();
        } else if (this.windUp >= 0) {
            this.aim();
        } else {
            this.meet();
        }
    }

    private void meet() {
        if (this.age > 70 || this.thrower.distanceTo(this.player()) < 3) {
            this.end();
            return;
        }
        this.small.walk(this.thrower.mob.position(), 1.25, 1.2);
        if (this.small.mob.distanceToSqr(this.thrower.mob) > 3 * 3) {
            this.thrower.walk(this.small.mob.position(), 1.1, 1.2);
        } else {
            this.thrower.stopWalking();
        }
        if (flat(this.small.mob, this.thrower.mob) < 1.5 && Math.abs(this.small.mob.getY() - this.thrower.mob.getY()) < 1.5) {
            this.mount(this.small.mob, this.thrower.mob);
            this.thrower.stopWalking();
            this.windUp = 0;
            Voice.call(this.thrower.mob);
            this.sound(this.thrower.mob, Compat.sound("item.crossbow.loading_start"), 1, 0.6F);
            this.nowVisible();
        }
    }

    private void aim() {
        this.thrower.lookAt(this.player());
        this.small.lookAt(this.player());
        if (!this.small.mob.isPassenger()) {
            this.end();
            return;
        }
        if (++this.windUp < 20) {
            return;
        }
        if (!this.thrower.sees(this.player())) {
            if (this.windUp > 50) {
                this.end();
            }
            return;
        }
        double distance = this.thrower.distanceTo(this.player());
        int ticks = (int) Math.max(9, Math.min(20, 6 + distance * 0.95));
        dismount(this.small.mob);
        Vec3 from = this.small.mob.position();
        Vec3 to = this.ahead(ticks * 0.6).add(0, 0.7, 0);
        push(this.small.mob, toss(from, to, ticks));
        Compat.swing(this.thrower.mob);
        this.sound(this.thrower.mob, SoundEvents.SNOWBALL_THROW, 1.4F, 0.5F);
        Voice.call(this.small.mob);
        this.release(this.thrower);
        this.flying = 0;
    }

    private void fly() {
        LivingEntity mob = this.small.mob;
        mob.resetFallDistance();
        if (++this.flying > 3 && mob.onGround() || this.flying > 45 || mob.isInWater()) {
            this.end();
        } else if (touches(mob, this.player())) {
            Compat.swing(this.small.mob);
            Compat.hit(this.level, this.small.mob, this.player());
            if (!this.isOver()) {
                this.end();
            }
        }
    }

    @Override
    public void blocked(DamageSource source) {
        if (this.flying >= 0 && source.getDirectEntity() == this.small.mob) {
            this.sendBack(this.player());
        }
    }

    @Override
    public void hurt(Member m, DamageSource source, float amount) {
        ServerPlayer by = playerBehind(source);
        if (by == null) {
            return;
        }
        if (this.flying >= 0 && m == this.small) {
            this.sendBack(by);
        } else if (this.windUp >= 0 && this.flying < 0) {
            this.beatenBy(by);
            this.end();
        }
    }

    private void sendBack(ServerPlayer by) {
        Vec3 away = flatDirection(by.position(), this.small.mob.position()).scale(1.15);
        push(this.small.mob, new Vec3(away.x, 0.5, away.z));
        this.beatenBy(by);
        this.end();
    }

    @Override
    protected void lost(Member m, ServerPlayer killer) {
        if (killer != null && (this.windUp >= 0 || this.flying >= 0) && (m == this.small || this.flying < 0)) {
            this.beatenBy(killer);
        }
        this.end();
    }

    @Override
    protected void cleanUp() {
        dismount(this.small.mob);
    }
}
