package com.nicvxz.mobsworktogether.play;

import com.nicvxz.mobsworktogether.Compat;
import com.nicvxz.mobsworktogether.team.Instinct;
import com.nicvxz.mobsworktogether.team.Member;
import com.nicvxz.mobsworktogether.team.Team;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.monster.hoglin.Hoglin;
import net.minecraft.world.entity.monster.hoglin.HoglinBase;
import net.minecraft.world.phys.Vec3;

public final class HogCharge extends Play {
    private static final int AIM = 28;
    private static final double SPEED = 0.68;
    private final Member hog;
    private final Vec3 danger;
    private int aim;
    private int run;
    private int dazed;
    private int hop;
    private Vec3 way;

    private HogCharge(Team team, Member hog, Vec3 danger) {
        super(PlayType.HOG_CHARGE, team);
        this.hog = hog;
        this.danger = danger;
        this.maxAge = 240;
        this.enlist(hog);
    }

    static Play plan(Team team) {
        ServerPlayer player = team.player;
        if (!team.isVisible()) {
            return null;
        }
        for (Member m : team.free(m -> m.mob instanceof HoglinBase && !m.mob.isBaby() && m.mob.onGround() && m.distanceTo(player) < 18
                && Math.abs(m.mob.getY() - player.getY()) < 2.5 && Instinct.target(m.mob) == player && m.sees(player))) {
            if (m.mob instanceof Hoglin && isScared(team.level, player.blockPosition())) {
                return null;
            }
            return new HogCharge(team, m, dangerNear(team.level, player.position()));
        }
        return null;
    }

    private static boolean isScared(ServerLevel level, BlockPos near) {
        for (BlockPos p : BlockPos.betweenClosed(near.offset(-7, -3, -7), near.offset(7, 3, 7))) {
            if (level.getBlockState(p).is(BlockTags.HOGLIN_REPELLENTS)) {
                return true;
            }
        }
        return false;
    }

    static Vec3 dangerNear(ServerLevel level, Vec3 from) {
        for (int far = 2; far <= 5; far++) {
            for (int i = 0; i < 12; i++) {
                double a = i * Math.PI / 6;
                Vec3 way = new Vec3(Math.cos(a), 0, Math.sin(a));
                if (isOpen(level, from, way, far) && isDeadly(level, from.add(way.scale(far)))) {
                    return way;
                }
            }
        }
        return null;
    }

    private static boolean isOpen(ServerLevel level, Vec3 from, Vec3 way, int far) {
        for (int i = 1; i <= far; i++) {
            BlockPos p = BlockPos.containing(from.add(way.scale(i)).add(0, 0.5, 0));
            if (isSolid(level, p) || isSolid(level, p.above())) {
                return false;
            }
        }
        return true;
    }

    private static boolean isSolid(ServerLevel level, BlockPos p) {
        return !level.getBlockState(p).getCollisionShape(level, p).isEmpty();
    }

    private static boolean isDeadly(ServerLevel level, Vec3 at) {
        BlockPos p = BlockPos.containing(at.x, at.y + 0.5, at.z);
        for (int i = 0; i < 6; i++) {
            if (level.getFluidState(p).is(FluidTags.LAVA)) {
                return true;
            }
            if (isSolid(level, p) || !level.getFluidState(p).isEmpty()) {
                return false;
            }
            p = p.below();
        }
        return true;
    }

    @Override
    protected void tick() {
        Mob mob = this.hog.mob;
        ServerPlayer player = this.player();
        if (this.dazed > 0) {
            this.hog.stopWalking();
            if (this.dazed % 8 == 0) {
                this.level.sendParticles(ParticleTypes.CRIT, mob.getX(), mob.getY() + mob.getBbHeight() + 0.3, mob.getZ(), 6, 0.4, 0.1, 0.4, 0.05);
            }
            if (--this.dazed == 0) {
                this.hog.restFromPlays(100);
                this.end();
            }
            return;
        }
        if (this.aim == 0 && this.age < 70 && !this.takesRunUp(mob, player)) {
            return;
        }
        if (++this.aim <= AIM) {
            this.hog.stopWalking();
            if (this.aim == 1) {
                this.sound(mob, Compat.sound("entity.hoglin.angry"), 1.5F, 0.7F);
                this.nowVisible();
            }
            if (this.aim % 7 == 0) {
                this.level.sendParticles(ParticleTypes.CAMPFIRE_COSY_SMOKE, mob.getX(), mob.getY() + 0.2, mob.getZ(), 3, 0.5, 0.05, 0.5, 0.01);
                this.sound(mob, Compat.sound("entity.hoglin.step"), 1.4F, 0.6F);
            }
            if (this.aim <= AIM - 9) {
                this.hog.lookAt(player);
                this.way = flatDirection(mob.position(), player.position());
            }
            this.turn(mob);
            return;
        }
        this.charge(mob, player);
    }

    private boolean takesRunUp(Mob mob, ServerPlayer player) {
        Vec3 behind = flatDirection(player.position(), mob.position());
        boolean close = flat(mob, player) < 5.5;
        boolean wrongSide = this.danger != null && behind.dot(this.danger) > -0.85;
        if (!close && !wrongSide) {
            return true;
        }
        Vec3 way = wrongSide ? this.danger.scale(-1) : behind;
        return this.hog.walk(player.position().add(way.scale(8)), 1.25, 1.5) || this.hog.failedPaths() > 1;
    }

    private void charge(Mob mob, ServerPlayer player) {
        this.turn(mob);
        this.run++;
        if (isDeadly(this.level, mob.position().add(this.way.scale(1.6)))) {
            push(mob, new Vec3(0, Math.min(0, mob.getDeltaMovement().y), 0));
            this.beatenBy(player);
            this.end();
            return;
        }
        double up = Math.min(0, mob.getDeltaMovement().y);
        if (this.hop > 0) {
            this.hop--;
            up = mob.getDeltaMovement().y;
        } else if (this.run > 2 && mob.horizontalCollision) {
            BlockPos front = BlockPos.containing(mob.position().add(this.way.scale(1.3)).add(0, 1.1, 0));
            if (isSolid(this.level, front) || isSolid(this.level, front.above())) {
                this.daze(player);
                return;
            }
            up = 0.46;
            this.hop = 7;
        }
        push(mob, new Vec3(this.way.x * SPEED, up, this.way.z * SPEED));
        if (this.run % 3 == 0) {
            this.sound(mob, Compat.sound("entity.hoglin.step"), 1.4F, 0.9F);
        }
        if (touches(mob, player)) {
            boolean shield = player.isBlocking();
            Compat.hit(this.level, mob, player);
            if (shield) {
                this.daze(player);
                return;
            }
            push(player, new Vec3(this.way.x * 0.95, 0.42, this.way.z * 0.95));
            this.hog.restFromPlays(60);
            this.end();
        } else if (this.run > 26) {
            this.beatenBy(player);
            this.end();
        }
    }

    private void daze(ServerPlayer player) {
        this.dazed = 50;
        this.sound(this.hog.mob, Compat.sound("entity.hoglin.hurt"), 1.2F, 0.7F);
        this.beatenBy(player);
    }

    private void turn(Mob mob) {
        if (this.way != null) {
            float yaw = (float) Math.toDegrees(Math.atan2(this.way.z, this.way.x)) - 90;
            mob.setYRot(yaw);
            mob.yBodyRot = yaw;
            mob.yHeadRot = yaw;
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
