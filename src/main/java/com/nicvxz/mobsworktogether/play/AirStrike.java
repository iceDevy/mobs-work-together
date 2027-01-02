package com.nicvxz.mobsworktogether.play;

import com.nicvxz.mobsworktogether.Compat;
import com.nicvxz.mobsworktogether.team.Member;
import com.nicvxz.mobsworktogether.team.Role;
import com.nicvxz.mobsworktogether.team.Team;
import com.nicvxz.mobsworktogether.team.Voice;
import java.util.Comparator;
import java.util.List;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.monster.Ghast;
import net.minecraft.world.entity.projectile.hurtingprojectile.LargeFireball;
import net.minecraft.world.phys.Vec3;

public final class AirStrike extends Play {
    private static final int SHOTS = 3;
    private static final int EVERY = 46;
    private final Member gunner;
    private final Member spotter;
    private final Ghast ghast;
    private Vec3 mark;
    private int clock = -24;
    private int shots;
    private int hits;

    private AirStrike(Team team, Member gunner, Member spotter) {
        super(PlayType.AIR_STRIKE, team);
        this.gunner = gunner;
        this.spotter = spotter;
        this.ghast = (Ghast) gunner.mob;
        this.maxAge = 300;
        this.enlist(gunner);
    }

    static Play plan(Team team) {
        ServerPlayer player = team.player;
        if (!team.isVisible()) {
            return null;
        }
        List<Member> spotters = team.free(m -> !(m.mob instanceof Ghast) && m.distanceTo(player) < 24 && m.sees(player));
        if (spotters.isEmpty()) {
            return null;
        }
        List<Ghast> ghasts = team.level.getEntitiesOfClass(Ghast.class, player.getBoundingBox().inflate(48, 36, 48), g -> g.isAlive() && !g.isNoAi() && g.distanceToSqr(player) > 10 * 10
                && (Member.of(g) == null ? Role.of(g) != null : Member.of(g).team == team && Member.of(g).isFree()) && g.hasLineOfSight(player));
        if (ghasts.isEmpty() || Homes.near(team.level, player.blockPosition())) {
            return null;
        }
        ghasts.sort(Comparator.comparingDouble(g -> g.distanceToSqr(player)));
        Member gunner = team.join(ghasts.get(0), Role.FLYER, false);
        return gunner == null ? null : new AirStrike(team, gunner, spotters.get(0));
    }

    @Override
    protected void tick() {
        ServerPlayer player = this.player();
        this.ghast.setTarget(null);
        this.face(this.mark == null ? player.position() : this.mark);
        if (this.age == 1) {
            Voice.call(this.spotter.mob);
            Compat.swing(this.spotter.mob);
            this.nowVisible();
        }
        this.clock++;
        if (this.clock < 0) {
            return;
        }
        if (this.shots >= SHOTS) {
            if (this.clock > 34) {
                if (this.hits == 0) {
                    this.beatenBy(player);
                }
                this.end();
            }
            return;
        }
        if (this.clock == 0) {
            this.mark = player.position();
            this.stepBack();
        } else if (this.clock == 12) {
            this.ghast.setCharging(true);
            this.sound(this.ghast, Compat.sound("entity.ghast.warn"), 6, 1);
        } else if (this.clock == 26) {
            this.ghast.setCharging(false);
            if (this.ghast.hasLineOfSight(player) && !Homes.near(this.level, player.blockPosition())) {
                this.shoot();
            }
            this.shots++;
            if (this.shots >= SHOTS) {
                this.clock = 0;
            }
        } else if (this.clock >= EVERY) {
            this.clock = -1;
            return;
        }
        if (this.clock <= 34 && this.clock % 3 == 0) {
            this.drawMark();
        }
    }

    private void drawMark() {
        double turn = this.clock * 0.13;
        for (int i = 0; i < 8; i++) {
            double a = i * Math.PI / 4 + turn;
            this.level.sendParticles(ParticleTypes.FLAME, this.mark.x + Math.cos(a) * 2, this.mark.y + 0.15, this.mark.z + Math.sin(a) * 2, 1, 0, 0, 0, 0);
        }
        this.level.sendParticles(ParticleTypes.LARGE_SMOKE, this.mark.x, this.mark.y + 0.1, this.mark.z, 1, 0.1, 0, 0.1, 0);
    }

    private void stepBack() {
        for (Member m : this.team.free(m -> Team.obeys(m.mob) && m.mob.position().distanceToSqr(this.mark) < 5 * 5)) {
            Vec3 away = flatDirection(this.mark, m.mob.position());
            m.order(this.mark.add(away.scale(6.5)), 1.35, 1, 34);
        }
    }

    private void face(Vec3 at) {
        float yaw = (float) Math.toDegrees(Math.atan2(at.z - this.ghast.getZ(), at.x - this.ghast.getX())) - 90;
        this.ghast.setYRot(yaw);
        this.ghast.yBodyRot = yaw;
        this.ghast.yHeadRot = yaw;
    }

    private void shoot() {
        Vec3 nose = flatDirection(this.ghast.position(), this.mark);
        Vec3 from = new Vec3(this.ghast.getX() + nose.x * 3.2, this.ghast.getY(0.5) + 0.3, this.ghast.getZ() + nose.z * 3.2);
        LargeFireball ball = Compat.bigFireball(this.level, this.ghast, this.mark.add(0, 0.4, 0).subtract(from), this.ghast.getExplosionPower());
        ball.setPos(from);
        this.level.addFreshEntity(ball);
        if (!this.ghast.isSilent()) {
            this.level.levelEvent(null, 1016, this.ghast.blockPosition(), 0);
        }
    }

    @Override
    public void playerHurt(DamageSource source, float amount) {
        if (this.shots > 0 && source.getEntity() == this.ghast) {
            this.hits++;
        }
    }

    @Override
    protected void lost(Member m, ServerPlayer killer) {
        if (killer != null) {
            this.beatenBy(killer);
        }
        this.end();
    }

    @Override
    protected void cleanUp() {
        this.ghast.setCharging(false);
        if (this.ghast.isAlive() && this.player() != null) {
            this.ghast.setTarget(this.player());
        }
    }
}
