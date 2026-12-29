package com.nicvxz.mobsworktogether.play;

import com.nicvxz.mobsworktogether.Compat;
import com.nicvxz.mobsworktogether.team.Member;
import com.nicvxz.mobsworktogether.team.Role;
import com.nicvxz.mobsworktogether.team.Team;
import com.nicvxz.mobsworktogether.team.Voice;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.monster.zombie.Drowned;
import net.minecraft.world.phys.Vec3;

public final class Undertow extends Play {
    private final Member diver;
    private int below;
    private int pull;

    private Undertow(Team team, Member diver) {
        super(PlayType.UNDERTOW, team);
        this.diver = diver;
        this.maxAge = 300;
        this.enlist(diver);
    }

    static Play plan(Team team) {
        if (!isSwimming(team.player)) {
            return null;
        }
        for (Member m : team.free(m -> m.mob instanceof Drowned && Team.obeys(m.mob) && m.mob.isInWater() && m.distanceTo(team.player) < 15)) {
            return new Undertow(team, m);
        }
        return null;
    }

    private static boolean isSwimming(ServerPlayer player) {
        return player.isInWater() && !player.isPassenger() && !player.level().getFluidState(player.blockPosition().below(2)).isEmpty();
    }

    @Override
    protected void tick() {
        ServerPlayer player = this.player();
        Drowned mob = (Drowned) this.diver.mob;
        double far = mob.distanceTo(player);
        if (!isSwimming(player) || far > 18 || this.pull > 0 && far > 4) {
            if (this.below > 0 && (this.pull == 0 || far > 4)) {
                this.beatenBy(player);
            }
            this.end();
            return;
        }
        mob.setSearchingForLand(true);
        mob.getNavigation().stop();
        Vec3 way = player.position().add(0, -1.7, 0).subtract(mob.position());
        double left = way.length();
        if (left > 0.3) {
            mob.setDeltaMovement(mob.getDeltaMovement().scale(0.4).add(way.scale(Math.min(0.24, 0.05 + left * 0.08) / left * 0.6)));
            float yaw = (float) Math.toDegrees(Math.atan2(way.z, way.x)) - 90;
            mob.setYRot(yaw);
            mob.yBodyRot = yaw;
        } else {
            mob.setDeltaMovement(mob.getDeltaMovement().scale(0.5));
        }
        this.diver.lookAt(player);
        if (this.pull == 0) {
            if (left > 1.4) {
                return;
            }
            if (this.below++ == 0) {
                Voice.call(mob);
                this.nowVisible();
            }
            this.level.sendParticles(ParticleTypes.BUBBLE, player.getX(), player.getY() - 0.4, player.getZ(), 4, 0.35, 0.2, 0.35, 0.05);
            if (this.below > 24) {
                this.pull = 1;
                this.sound(player, Compat.sound("entity.player.splash.high_speed"), 0.8F, 0.7F);
            }
            return;
        }
        if (++this.pull > 60) {
            this.end();
        } else if (this.pull % 3 == 0) {
            Vec3 v = Compat.movement(player);
            push(player, new Vec3(v.x * 0.8, Math.max(-0.22, Math.min(0, v.y) - 0.1), v.z * 0.8));
        }
    }

    @Override
    public void hurt(Member m, DamageSource source, float amount) {
        ServerPlayer by = playerBehind(source);
        if (by != null) {
            if (this.below > 0) {
                this.beatenBy(by);
            }
            m.restFromPlays(140);
            this.end();
        }
    }

    @Override
    protected void lost(Member m, ServerPlayer killer) {
        if (killer != null && this.below > 0) {
            this.beatenBy(killer);
        }
        this.end();
    }

    @Override
    protected void cleanUp() {
        ((Drowned) this.diver.mob).setSearchingForLand(false);
    }
}
