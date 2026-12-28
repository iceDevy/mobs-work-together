package com.nicvxz.mobsworktogether.play;

import com.nicvxz.mobsworktogether.Compat;
import com.nicvxz.mobsworktogether.mixin.BlazeInvoker;
import com.nicvxz.mobsworktogether.team.Member;
import com.nicvxz.mobsworktogether.team.Team;
import com.nicvxz.mobsworktogether.team.Voice;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.monster.Blaze;
import net.minecraft.world.entity.projectile.hurtingprojectile.SmallFireball;
import net.minecraft.world.phys.Vec3;

public final class Crossfire extends Play {
    private final List<Member> blazes;
    private final double[] angles;
    private int phase;
    private int timer;
    private int shots;
    private int hits;

    private Crossfire(Team team, List<Member> blazes) {
        super(PlayType.CROSSFIRE, team);
        this.blazes = blazes;
        this.maxAge = 300;
        this.angles = new double[blazes.size()];
        Vec3 c = team.player.position();
        double x = 0;
        double z = 0;
        for (Member m : blazes) {
            Vec3 way = flatDirection(c, m.mob.position());
            x += way.x;
            z += way.z;
        }
        double middle = Math.atan2(z, x);
        blazes.sort(Comparator.comparingDouble(m -> {
            double a = Math.atan2(m.mob.getZ() - c.z, m.mob.getX() - c.x) - middle;
            return Math.atan2(Math.sin(a), Math.cos(a));
        }));
        int n = blazes.size();
        for (int i = 0; i < n; i++) {
            this.angles[i] = middle + Math.toRadians(n == 2 ? (i == 0 ? -78 : 78) : (i - 1) * 112);
            this.enlist(blazes.get(i));
        }
    }

    static Play plan(Team team) {
        if (!team.isVisible()) {
            return null;
        }
        List<Member> blazes = team.free(m -> m.mob instanceof Blaze && m.sees(team.player) && m.distanceTo(team.player) < 24);
        return blazes.size() < 2 ? null : new Crossfire(team, new ArrayList<>(blazes.subList(0, Math.min(3, blazes.size()))));
    }

    @Override
    protected void tick() {
        ServerPlayer player = this.player();
        this.timer++;
        if (this.phase < 2) {
            boolean ready = true;
            for (int i = 0; i < this.blazes.size(); i++) {
                Member m = this.blazes.get(i);
                Vec3 spot = player.position().add(Math.cos(this.angles[i]) * 9, 0, Math.sin(this.angles[i]) * 9);
                ready &= m.walk(spot, 1.6, 2.5);
                m.lookAt(player);
            }
            if (this.phase == 0 && this.timer == 1) {
                Voice.call(this.blazes.get(0).mob);
                this.nowVisible();
            }
            if (this.phase == 0 && (ready || this.timer > 110)) {
                this.phase = 1;
                this.timer = 0;
                this.blazes.forEach(m -> ((BlazeInvoker) m.mob).mwt$charged(true));
            } else if (this.phase == 1 && this.timer > 24) {
                this.phase = 2;
                this.timer = 0;
            }
        } else if (this.phase == 2) {
            this.blazes.forEach(m -> m.lookAt(player));
            if (this.timer % 7 == 0) {
                Member m = this.blazes.get(this.shots % this.blazes.size());
                if (m.sees(player)) {
                    this.shoot(m.mob, player);
                }
                if (++this.shots >= this.blazes.size() * 3) {
                    this.phase = 3;
                    this.timer = 0;
                    this.calmDown();
                }
            }
        } else if (this.timer > 26) {
            if (this.hits == 0) {
                this.beatenBy(player);
            }
            this.end();
        }
    }

    private void shoot(Mob mob, ServerPlayer player) {
        double far = Math.sqrt(mob.distanceTo(player)) * 0.35;
        Vec3 way = new Vec3(this.random().triangle(player.getX() - mob.getX(), far), player.getY(0.5) - mob.getY(0.5), this.random().triangle(player.getZ() - mob.getZ(), far));
        SmallFireball ball = Compat.fireball(this.level, mob, way);
        ball.setPos(ball.getX(), mob.getY(0.5) + 0.5, ball.getZ());
        this.level.addFreshEntity(ball);
        if (!mob.isSilent()) {
            this.level.levelEvent(null, 1018, mob.blockPosition(), 0);
        }
    }

    private void calmDown() {
        for (Member m : this.blazes) {
            if (m.mob.isAlive()) {
                ((BlazeInvoker) m.mob).mwt$charged(false);
            }
        }
    }

    @Override
    public void playerHurt(DamageSource source, float amount) {
        if (this.phase >= 2 && source.getDirectEntity() instanceof SmallFireball) {
            this.hits++;
        }
    }

    @Override
    protected void lost(Member m, ServerPlayer killer) {
        this.blazes.remove(m);
        if (killer != null) {
            this.beatenBy(killer);
        }
        if (this.blazes.size() < 2) {
            this.end();
        }
    }

    @Override
    protected void cleanUp() {
        this.calmDown();
    }
}
