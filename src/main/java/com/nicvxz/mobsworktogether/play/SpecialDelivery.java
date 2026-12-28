package com.nicvxz.mobsworktogether.play;

import com.nicvxz.mobsworktogether.Compat;
import com.nicvxz.mobsworktogether.team.Member;
import com.nicvxz.mobsworktogether.team.Role;
import com.nicvxz.mobsworktogether.team.Team;
import com.nicvxz.mobsworktogether.team.Voice;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.monster.Creeper;
import net.minecraft.world.entity.monster.Enderman;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

public final class SpecialDelivery extends Play {
    private final Member porter;
    private final Member parcel;
    private Vec3 address;
    private int since;
    private boolean carrying;
    private boolean delivered;
    private int tries;

    private SpecialDelivery(Team team, Member porter, Member parcel) {
        super(PlayType.SPECIAL_DELIVERY, team);
        this.porter = porter;
        this.parcel = parcel;
        this.maxAge = 260;
        this.enlist(porter);
        this.enlist(parcel);
    }

    static Play plan(Team team) {
        if (!team.isVisible()) {
            return null;
        }
        List<Member> porters = team.free(m -> m.role == Role.PORTER && m.mob instanceof Enderman e && e.getTarget() == team.player && !e.isInWaterOrRain()
                && e.getCarriedBlock() == null);
        if (porters.isEmpty()) {
            return null;
        }
        List<Member> parcels = team.free(m -> (m.role == Role.FRONT || m.role == Role.BOMBER) && Team.obeys(m.mob) && !Team.isLit(m.mob) && m.mob.onGround()
                && m.distanceTo(team.player) > 5 && m.mob.distanceToSqr(porters.get(0).mob) < 30 * 30);
        if (!parcels.isEmpty() && Homes.near(team.level, team.player.blockPosition())) {
            parcels.removeIf(m -> m.mob instanceof Creeper || !team.level.canSeeSky(team.player.blockPosition()));
        }
        return parcels.isEmpty() ? null : new SpecialDelivery(team, porters.get(0), parcels.get(team.level.getRandom().nextInt(parcels.size())));
    }

    @Override
    protected void tick() {
        Enderman e = (Enderman) this.porter.mob;
        Mob p = this.parcel.mob;
        this.since++;
        if (this.delivered) {
            if (this.since > 110) {
                this.end();
            }
            return;
        }
        if (!this.carrying) {
            this.parcel.stopWalking();
            this.parcel.lookAt(e);
            if (e.distanceToSqr(p) > 2.2 * 2.2) {
                if (this.since % 8 == 1) {
                    double a = this.random().nextDouble() * Math.PI * 2;
                    Compat.teleport(e, p.getX() + Math.cos(a) * 1.4, p.getY() + 0.5, p.getZ() + Math.sin(a) * 1.4);
                    if (++this.tries > 6) {
                        this.end();
                    }
                }
                return;
            }
            this.porter.stopWalking();
            this.porter.lookAt(p);
            if (this.since < 14) {
                return;
            }
            this.mount(p, e);
            this.carrying = p.isPassenger();
            this.since = 0;
            this.address = this.pickAddress(e);
            if (!this.carrying || this.address == null) {
                this.end();
                return;
            }
            Voice.call(e);
            this.nowVisible();
            return;
        }
        if (!p.isPassenger()) {
            this.end();
            return;
        }
        this.porter.stopWalking();
        this.porter.lookAt(this.player());
        this.level.sendParticles(ParticleTypes.PORTAL, this.address.x, this.address.y + 0.9, this.address.z, 14, 0.35, 0.7, 0.35, 0.3);
        if (this.since == 1 || this.since == 13) {
            this.level.playSound(null, this.address.x, this.address.y, this.address.z, SoundEvents.ENDERMAN_TELEPORT, e.getSoundSource(), 0.6F, 0.5F);
        }
        if (this.since < 26) {
            return;
        }
        boolean there = Compat.teleport(e, this.address.x, this.address.y + 0.5, this.address.z);
        dismount(p);
        if (there) {
            p.snapTo(this.address.x, this.address.y, this.address.z, p.getYRot(), 0);
            double a = Math.atan2(this.address.z - this.player().getZ(), this.address.x - this.player().getX()) + (this.random().nextBoolean() ? 1.6 : -1.6);
            Compat.teleport(e, this.player().getX() + Math.cos(a) * 7, this.player().getY() + 1, this.player().getZ() + Math.sin(a) * 7);
        }
        p.setTarget(this.player());
        this.delivered = true;
        this.since = 0;
        this.porter.ownWill = true;
        this.parcel.ownWill = true;
        if (!there) {
            this.end();
        }
    }

    private Vec3 pickAddress(Enderman e) {
        ServerPlayer player = this.player();
        boolean home = Homes.near(this.level, player.blockPosition());
        if (home && this.parcel.mob instanceof Creeper) {
            return null;
        }
        double back = Math.toRadians(player.getYRot() + 90) + Math.PI;
        for (int off : new int[] {0, 35, -35, 70, -70, 110, -110, 150, -150}) {
            for (double r : new double[] {3.6, 4.6, 2.8}) {
                double x = player.getX() + Math.cos(back + Math.toRadians(off)) * r;
                double z = player.getZ() + Math.sin(back + Math.toRadians(off)) * r;
                for (int dy : new int[] {0, 1, -1, 2, -2}) {
                    BlockPos b = BlockPos.containing(x, player.getY() + dy, z);
                    if (this.level.getBlockState(b.below()).isCollisionShapeFullBlock(this.level, b.below())
                            && this.level.noCollision(new AABB(x - 0.35, b.getY() + 0.01, z - 0.35, x + 0.35, b.getY() + 2.95, z + 0.35))
                            && this.level.getFluidState(b).isEmpty() && !(home && !this.level.canSeeSky(b))) {
                        return new Vec3(x, b.getY(), z);
                    }
                }
            }
        }
        return null;
    }

    @Override
    public void hurt(Member m, DamageSource source, float amount) {
        ServerPlayer by = playerBehind(source);
        if (by != null && this.carrying && !this.delivered) {
            this.beatenBy(by);
            this.end();
        }
    }

    @Override
    protected void lost(Member m, ServerPlayer killer) {
        if (killer != null && (this.carrying || this.delivered) && (m == this.parcel || !this.delivered)) {
            this.beatenBy(killer);
        }
        if (!this.delivered || m == this.parcel) {
            this.end();
        }
    }

    @Override
    protected void cleanUp() {
        dismount(this.parcel.mob);
    }
}
