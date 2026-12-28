package com.nicvxz.mobsworktogether.play;

import com.nicvxz.mobsworktogether.Compat;
import com.nicvxz.mobsworktogether.team.Member;
import com.nicvxz.mobsworktogether.team.Team;
import com.nicvxz.mobsworktogether.team.Voice;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.monster.zombie.Drowned;
import net.minecraft.world.entity.vehicle.boat.AbstractBoat;
import net.minecraft.world.phys.Vec3;

public final class BoatFlip extends Play {
    private final List<Member> hands;
    private final AbstractBoat boat;
    private int shaking;
    private int seen;

    private BoatFlip(Team team, List<Member> hands, AbstractBoat boat) {
        super(PlayType.BOAT_FLIP, team);
        this.hands = hands;
        this.boat = boat;
        this.maxAge = 400;
        hands.forEach(this::enlist);
    }

    static Play plan(Team team) {
        if (!(team.player.getVehicle() instanceof AbstractBoat boat) || !boat.isInWater()) {
            return null;
        }
        List<Member> hands = team.free(m -> m.mob instanceof Drowned && Team.obeys(m.mob) && m.mob.isInWater() && m.mob.distanceToSqr(boat) < 16 * 16);
        return hands.isEmpty() ? null : new BoatFlip(team, new ArrayList<>(hands.subList(0, Math.min(3, hands.size()))), boat);
    }

    @Override
    protected void tick() {
        if (this.player().getVehicle() != this.boat || !this.boat.isAlive() || this.boat.distanceToSqr(this.hands.get(0).mob) > 26 * 26) {
            if (this.seen > 0 && this.player().getVehicle() == this.boat) {
                this.beatenBy(this.player());
            }
            this.end();
            return;
        }
        int below = 0;
        for (int i = 0; i < this.hands.size(); i++) {
            Mob mob = this.hands.get(i).mob;
            ((Drowned) mob).setSearchingForLand(true);
            mob.getNavigation().stop();
            double a = Math.PI * 2 * i / this.hands.size() + 0.6;
            Vec3 spot = this.boat.position().add(Math.cos(a) * 0.55, -1.75, Math.sin(a) * 0.55);
            Vec3 way = spot.subtract(mob.position());
            double far = way.length();
            if (far > 0.3) {
                Vec3 v = way.scale(Math.min(0.26, 0.06 + far * 0.08) / far);
                mob.setDeltaMovement(mob.getDeltaMovement().scale(0.4).add(v.scale(0.6)));
                float yaw = (float) Math.toDegrees(Math.atan2(way.z, way.x)) - 90;
                mob.setYRot(yaw);
                mob.yBodyRot = yaw;
            } else {
                mob.setDeltaMovement(mob.getDeltaMovement().scale(0.5));
            }
            this.hands.get(i).lookAt(this.player());
            below += far < 1.3 ? 1 : 0;
        }
        if (below == 0) {
            this.shaking = 0;
            return;
        }
        if (this.shaking++ == 0 && this.seen == 0) {
            Voice.call(this.hands.get(0).mob);
            this.nowVisible();
        }
        this.seen++;
        Compat.shake(this.boat);
        if (this.shaking % 9 == 0) {
            this.level.sendParticles(ParticleTypes.SPLASH, this.boat.getX(), this.boat.getY() + 0.4, this.boat.getZ(), 18, 0.8, 0.1, 0.8, 0.1);
            this.sound(this.boat, SoundEvents.BOAT_PADDLE_WATER, 1.1F, 0.7F);
            for (Member m : this.hands) {
                Compat.swing(m.mob);
            }
        }
    }

    @Override
    public void hurt(Member m, DamageSource source, float amount) {
        ServerPlayer by = playerBehind(source);
        if (by != null) {
            this.letGo(m, by);
        }
    }

    @Override
    protected void lost(Member m, ServerPlayer killer) {
        this.letGo(m, killer);
    }

    private void letGo(Member m, ServerPlayer by) {
        if (!this.hands.remove(m)) {
            return;
        }
        if (m.mob.isAlive()) {
            ((Drowned) m.mob).setSearchingForLand(false);
            m.mob.setDeltaMovement(0, -0.25, 0);
            this.release(m);
            m.restFromPlays(120);
        }
        if (this.hands.isEmpty()) {
            if (by != null && this.seen > 0) {
                this.beatenBy(by);
            }
            this.end();
        }
    }

    @Override
    protected void cleanUp() {
        for (Member m : this.hands) {
            ((Drowned) m.mob).setSearchingForLand(false);
        }
    }
}
