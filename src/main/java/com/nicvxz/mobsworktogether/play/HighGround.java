package com.nicvxz.mobsworktogether.play;

import com.nicvxz.mobsworktogether.Compat;
import com.nicvxz.mobsworktogether.team.Member;
import com.nicvxz.mobsworktogether.team.Role;
import com.nicvxz.mobsworktogether.team.Team;
import com.nicvxz.mobsworktogether.team.Voice;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.monster.skeleton.AbstractSkeleton;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.item.BowItem;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.pathfinder.Path;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

public final class HighGround extends Play {
    private final Member archer;
    private final Vec3 spot;
    private int up;
    private int draw;

    private HighGround(Team team, Member archer, BlockPos spot) {
        super(PlayType.HIGH_GROUND, team);
        this.archer = archer;
        this.spot = Vec3.atBottomCenterOf(spot);
        this.maxAge = 620;
        this.enlist(archer);
    }

    static Play plan(Team team) {
        ServerPlayer player = team.player;
        if (!team.isVisible()) {
            return null;
        }
        for (Member m : team.free(m -> m.role == Role.ARCHER && m.mob instanceof AbstractSkeleton && m.mob.isHolding(s -> s.getItem() instanceof BowItem) && Team.obeys(m.mob)
                && m.distanceTo(player) > 6 && m.distanceTo(player) < 24 && m.mob.getY() - player.getY() < 2)) {
            BlockPos best = null;
            for (int i = 0; i < 18; i++) {
                double a = team.level.getRandom().nextDouble() * Math.PI * 2;
                double r = 7 + team.level.getRandom().nextDouble() * 9;
                BlockPos p = team.level.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, BlockPos.containing(player.getX() + Math.cos(a) * r, 0, player.getZ() + Math.sin(a) * r));
                double above = p.getY() - player.getY();
                if (above < 2 || above > 7 || best != null && p.getY() <= best.getY() || !Compat.isWalkable(m.mob, p) || !canShoot(team.level, m, p, player)) {
                    continue;
                }
                best = p;
            }
            if (best == null) {
                return null;
            }
            Path path = team.manager.findPath(m.mob, best, 0);
            return path != null && path.canReach() ? new HighGround(team, m, best) : null;
        }
        return null;
    }

    static boolean hillNear(ServerPlayer player) {
        for (int i = 0; i < 48; i++) {
            double a = Math.PI * 2 * i / 16;
            double r = 8 + i / 16 * 3;
            BlockPos p = player.level().getHeightmapPos(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, BlockPos.containing(player.getX() + Math.cos(a) * r, 0, player.getZ() + Math.sin(a) * r));
            double above = p.getY() - player.getY();
            if (above >= 2 && above <= 7) {
                return true;
            }
        }
        return false;
    }

    private static boolean canShoot(ServerLevel level, Member m, BlockPos from, ServerPlayer player) {
        return level.clip(new ClipContext(Vec3.atBottomCenterOf(from).add(0, 1.7, 0), player.getEyePosition(), ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, m.mob))
                .getType() == HitResult.Type.MISS;
    }

    @Override
    protected void tick() {
        ServerPlayer player = this.player();
        if (this.up == 0) {
            if (this.archer.walk(this.spot, 1.25, 0.8)) {
                this.up = 1;
                Voice.call(this.archer.mob);
                this.nowVisible();
            } else if (this.age > 240 || this.archer.failedPaths() > 3) {
                this.end();
            }
            return;
        }
        this.up++;
        double distance = this.archer.distanceTo(player);
        if (this.up > 320 || distance > 26 || distance < 4 || player.getY() >= this.archer.mob.getY() - 0.5) {
            this.end();
            return;
        }
        this.archer.lookAt(player);
        if (!this.archer.sees(player)) {
            this.archer.mob.stopUsingItem();
            this.draw = 0;
            return;
        }
        this.draw++;
        if (this.draw == 24) {
            this.archer.mob.startUsingItem(ProjectileUtil.getWeaponHoldingHand(this.archer.mob, Items.BOW));
        } else if (this.draw >= 46) {
            this.draw = 0;
            this.archer.mob.stopUsingItem();
            ((AbstractSkeleton) this.archer.mob).performRangedAttack(player, BowItem.getPowerForTime(20));
        }
    }

    @Override
    protected void lost(Member m, ServerPlayer killer) {
        if (killer != null && this.up > 0) {
            this.beatenBy(killer);
        }
        this.end();
    }
}
