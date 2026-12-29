package com.nicvxz.mobsworktogether.play;

import com.nicvxz.mobsworktogether.Compat;
import com.nicvxz.mobsworktogether.team.Member;
import com.nicvxz.mobsworktogether.team.Role;
import com.nicvxz.mobsworktogether.team.Team;
import com.nicvxz.mobsworktogether.team.Voice;
import com.nicvxz.mobsworktogether.mixin.RavagerAccessor;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.monster.Ravager;
import net.minecraft.world.phys.Vec3;

public final class Ram extends Play {
    private static final int AIM = 30;
    private final Member beast;
    private Vec3 way;
    private int run;
    private int slow;
    private boolean struck;

    private Ram(Team team, Member beast) {
        super(PlayType.RAM, team);
        this.beast = beast;
        this.maxAge = 120;
        this.enlist(beast);
    }

    static Play plan(Team team) {
        ServerPlayer player = team.player;
        for (Member m : team.byDistance(m -> m.mob instanceof Ravager r && m.play == null && Team.obeys(r) && r.onGround() && r.getStunnedTick() == 0 && r.getRoarTick() == 0
                && m.distanceTo(player) > 5 && m.distanceTo(player) < 22 && Math.abs(r.getY() - player.getY()) < 3 && m.sees(player))) {
            return new Ram(team, m);
        }
        return null;
    }

    @Override
    protected void tick() {
        Mob mob = this.beast.mob;
        ServerPlayer player = this.player();
        if (this.age <= AIM) {
            this.beast.stopWalking();
            if (this.age == 1) {
                this.sound(mob, Compat.sound("entity.ravager.roar"), 1.6F, 0.8F);
                this.nowVisible();
                this.clearTheWay();
            }
            if (this.age % 6 == 0) {
                this.level.sendParticles(ParticleTypes.CAMPFIRE_COSY_SMOKE, mob.getX(), mob.getY() + 0.2, mob.getZ(), 3, 0.7, 0.05, 0.7, 0.01);
                this.sound(mob, Compat.sound("entity.ravager.step"), 1.2F, 0.6F);
            }
            if (this.age <= AIM - 10) {
                this.beast.lookAt(player);
                this.way = flatDirection(mob.position(), player.position());
            }
            this.turn(mob);
            return;
        }
        this.turn(mob);
        this.run++;
        push(mob, new Vec3(this.way.x * 0.85, mob.onGround() ? 0 : Math.min(0, mob.getDeltaMovement().y), this.way.z * 0.85));
        if (this.run % 3 == 0) {
            this.sound(mob, Compat.sound("entity.ravager.step"), 1.4F, 0.9F);
        }
        if (touches(mob, player)) {
            this.struck = true;
            boolean up = player.isBlocking();
            Compat.hit(this.level, mob, player);
            if (up) {
                this.daze();
                this.beatenBy(player);
            } else {
                push(player, new Vec3(this.way.x * 1.1, 0.45, this.way.z * 1.1));
            }
            this.end();
            return;
        }
        this.slow = this.run > 3 && mob.horizontalCollision ? this.slow + 1 : 0;
        if (this.slow > 1) {
            this.daze();
            this.beatenBy(player);
            this.end();
        } else if (this.run > 24) {
            this.beatenBy(player);
            this.end();
        }
    }

    private void turn(Mob mob) {
        if (this.way != null) {
            float yaw = (float) Math.toDegrees(Math.atan2(this.way.z, this.way.x)) - 90;
            mob.setYRot(yaw);
            mob.yBodyRot = yaw;
            mob.yHeadRot = yaw;
        }
    }

    private void daze() {
        Mob mob = this.beast.mob;
        ((RavagerAccessor) mob).mwt$stun(60);
        this.level.broadcastEntityEvent(mob, (byte) 39);
        this.sound(mob, Compat.sound("entity.ravager.stunned"), 1.2F, 1);
    }

    private void clearTheWay() {
        Vec3 from = this.beast.mob.position();
        Vec3 line = flatDirection(from, this.player().position());
        for (Member m : this.team.free(m -> m != this.beast && Team.obeys(m.mob))) {
            Vec3 off = m.mob.position().subtract(from);
            double along = off.x * line.x + off.z * line.z;
            double side = off.x * -line.z + off.z * line.x;
            if (along > 0 && along < 24 && Math.abs(side) < 3) {
                double s = side < 0 ? -4 : 4;
                m.order(from.add(line.scale(along)).add(-line.z * s, 0, line.x * s), 1.35, 1, 40);
            }
        }
    }

    @Override
    public void blocked(DamageSource source) {
        if (this.struck) {
            this.beatenBy(this.player());
        }
    }

    @Override
    protected void lost(Member m, ServerPlayer killer) {
        if (killer != null) {
            this.beatenBy(killer);
        }
        this.end();
    }
}
