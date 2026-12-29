package com.nicvxz.mobsworktogether.play;

import com.nicvxz.mobsworktogether.Compat;
import com.nicvxz.mobsworktogether.team.Member;
import com.nicvxz.mobsworktogether.team.Role;
import com.nicvxz.mobsworktogether.team.Team;
import com.nicvxz.mobsworktogether.team.Voice;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.monster.zombie.Zombie;
import net.minecraft.world.phys.Vec3;

public final class PlayDead extends Play {
    private final Member actor;
    private int lying;
    private int awake;

    private PlayDead(Team team, Member actor) {
        super(PlayType.PLAY_DEAD, team);
        this.actor = actor;
        this.maxAge = 460;
        this.enlist(actor);
    }

    static Play plan(Team team) {
        if (team.size() < 2 || !team.isVisible()) {
            return null;
        }
        for (Member m : team.free(m -> m.role == Role.FRONT && m.mob instanceof Zombie && !m.mob.isBaby() && Team.obeys(m.mob) && m.mob.onGround()
                && !m.mob.isInWater() && !m.mob.isOnFire() && m.mob.getHealth() < m.mob.getMaxHealth() * 0.6F
                && m.distanceTo(team.player) > 2.8 && m.distanceTo(team.player) < 14)) {
            return new PlayDead(team, m);
        }
        return null;
    }

    @Override
    protected void tick() {
        Mob mob = this.actor.mob;
        ServerPlayer player = this.player();
        if (this.awake > 0) {
            if (++this.awake == 14) {
                mob.setPose(Pose.STANDING);
                if (this.actor.distanceTo(player) < 6 && mob.onGround()) {
                    Vec3 way = flatDirection(mob.position(), player.position()).scale(0.42);
                    push(mob, new Vec3(way.x, 0.32, way.z));
                }
                Compat.swing(mob);
                this.actor.ownWill = true;
            } else if (this.awake > 120) {
                this.end();
            }
            return;
        }
        if (this.lying++ == 0) {
            this.actor.stopWalking();
            mob.setAggressive(false);
            mob.setPose(Pose.SLEEPING);
            this.sound(mob, Compat.sound("entity.zombie.death"), 1, 1);
        }
        this.actor.stopWalking();
        mob.setAggressive(false);
        if (this.lying % 20 == 0 && mob.getHealth() < mob.getMaxHealth() * 0.6F) {
            mob.heal(1);
        }
        if (this.lying % 45 == 0) {
            this.level.sendParticles(ParticleTypes.WHITE_ASH, mob.getX(), mob.getY() + 0.4, mob.getZ(), 4, 0.3, 0.1, 0.3, 0);
            this.sound(mob, Compat.sound("entity.zombie.ambient"), 0.25F, 0.6F);
        }
        if (this.lying > 20 && this.actor.distanceTo(player) < 2.7 || this.lying > 280 || mob.isOnFire()) {
            this.wake();
        }
    }

    private void wake() {
        this.awake = 1;
        Voice.call(this.actor.mob);
        this.nowVisible();
    }

    @Override
    public void hurt(Member m, DamageSource source, float amount) {
        ServerPlayer by = playerBehind(source);
        if (this.awake == 0 && by != null && m.mob.isAlive()) {
            this.beatenBy(by);
            this.end();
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
        if (this.actor.mob.isAlive() && this.actor.mob.getPose() == Pose.SLEEPING) {
            this.actor.mob.setPose(Pose.STANDING);
        }
    }
}
