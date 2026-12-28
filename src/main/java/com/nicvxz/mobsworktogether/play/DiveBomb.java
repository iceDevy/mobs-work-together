package com.nicvxz.mobsworktogether.play;

import com.nicvxz.mobsworktogether.Compat;
import com.nicvxz.mobsworktogether.mixin.PhantomAccessor;
import com.nicvxz.mobsworktogether.team.Member;
import com.nicvxz.mobsworktogether.team.Role;
import com.nicvxz.mobsworktogether.team.Team;
import java.util.List;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.monster.Creeper;
import net.minecraft.world.entity.monster.Phantom;
import net.minecraft.world.phys.Vec3;

public final class DiveBomb extends Play {
    private static final double HEIGHT = 7.5;

    private final Member phantom;
    private final Member cargo;
    private boolean carrying;
    private boolean dropped;
    private int since;

    private DiveBomb(Team team, Member phantom, Member cargo) {
        super(PlayType.DIVE_BOMB, team);
        this.phantom = phantom;
        this.cargo = cargo;
        this.maxAge = 420;
        this.enlist(phantom);
        this.enlist(cargo);
    }

    static Play plan(Team team) {
        if (!team.level.canSeeSky(team.player.blockPosition().above())) {
            return null;
        }
        List<Member> phantoms = team.free(m -> m.mob instanceof Phantom && m.distanceTo(team.player) < 50);
        if (phantoms.isEmpty()) {
            return null;
        }
        List<Member> cargo = team.free(m -> (m.role == Role.BOMBER || m.role == Role.FRONT) && Team.obeys(m.mob) && !Team.isLit(m.mob) && m.mob.onGround()
                && m.distanceTo(team.player) > 6 && m.distanceTo(team.player) < 30 && team.level.canSeeSky(m.mob.blockPosition().above(2)));
        if (cargo.isEmpty()) {
            return null;
        }
        if (cargo.stream().anyMatch(m -> m.mob instanceof Creeper) && Homes.near(team.level, team.player.blockPosition())) {
            cargo.removeIf(m -> m.mob instanceof Creeper);
        }
        return cargo.isEmpty() ? null : new DiveBomb(team, phantoms.get(0), cargo.get(0));
    }

    private void flyTo(Vec3 to, double speed) {
        Mob p = this.phantom.mob;
        ((PhantomAccessor) p).mwt$moveTarget(to);
        Vec3 way = to.subtract(p.position());
        double far = way.length();
        if (far > 0.01) {
            Vec3 v = way.scale(Math.min(speed, 0.1 + far * 0.15) / far);
            p.setDeltaMovement(p.getDeltaMovement().scale(0.7).add(v.scale(0.3)));
            float yaw = (float) Math.toDegrees(Math.atan2(way.z, way.x)) - 90;
            if (way.x * way.x + way.z * way.z > 0.5) {
                p.setYRot(yaw);
                p.yBodyRot = yaw;
            }
        }
    }

    @Override
    protected void tick() {
        Mob p = this.phantom.mob;
        Mob c = this.cargo.mob;
        ServerPlayer player = this.player();
        this.since++;
        if (this.dropped) {
            c.fallDistance = Math.min(c.fallDistance, 5);
            if (c instanceof Creeper creeper && c.onGround()) {
                if (this.since < 90 && this.cargo.distanceTo(player) < 5) {
                    this.cargo.stopWalking();
                    creeper.setSwellDir(1);
                    return;
                }
                creeper.setSwellDir(-1);
            }
            if (c.onGround() || this.since > 90) {
                this.end();
            }
            return;
        }
        if (!this.carrying) {
            if (this.since > 220) {
                this.end();
                return;
            }
            this.cargo.stopWalking();
            this.cargo.lookAt(p);
            this.flyTo(c.position().add(0, c.getBbHeight() * 0.4, 0), 0.75);
            if (p.distanceToSqr(c.getX(), c.getY() + 0.8, c.getZ()) < 2.3 * 2.3) {
                this.mount(c, p);
                this.carrying = c.isPassenger();
                this.since = 0;
                this.sound(p, SoundEvents.PHANTOM_SWOOP, 2, 0.9F);
                this.nowVisible();
            }
            return;
        }
        if (!c.isPassenger() || c instanceof Creeper && this.since % 15 == 14 && Homes.near(this.level, player.blockPosition())) {
            this.end();
            return;
        }
        Vec3 above = this.ahead(8).add(0, HEIGHT, 0);
        double away = Math.sqrt(flatSqr(p.position(), above));
        this.flyTo(p.getY() < above.y - 1.5 && away > 4 ? new Vec3(p.getX() + (above.x - p.getX()) * 0.2, above.y, p.getZ() + (above.z - p.getZ()) * 0.2) : above, 0.6);
        if (away < 1.6 && p.getY() > player.getY() + 5) {
            dismount(c);
            Vec3 lead = Compat.movement(player);
            push(c, new Vec3(Math.max(-0.3, Math.min(0.3, lead.x)), -0.35, Math.max(-0.3, Math.min(0.3, lead.z))));
            this.sound(p, SoundEvents.PHANTOM_FLAP, 2, 1.1F);
            this.dropped = true;
            this.since = 0;
            this.release(this.phantom);
        } else if (this.since > 200) {
            this.end();
        }
    }

    @Override
    public void hurt(Member m, DamageSource source, float amount) {
        ServerPlayer by = playerBehind(source);
        if (by != null && this.carrying && (!this.dropped || m == this.cargo && !m.mob.onGround())) {
            this.beatenBy(by);
            this.end();
        }
    }

    @Override
    protected void lost(Member m, ServerPlayer killer) {
        if (m == this.phantom && this.dropped) {
            return;
        }
        if (killer != null && this.carrying) {
            this.beatenBy(killer);
        }
        this.end();
    }

    @Override
    protected void cleanUp() {
        dismount(this.cargo.mob);
    }
}
