package com.nicvxz.mobsworktogether.team;

import com.nicvxz.mobsworktogether.Compat;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.navigation.GroundPathNavigation;
import net.minecraft.world.entity.ai.navigation.PathNavigation;
import net.minecraft.world.level.pathfinder.Path;
import net.minecraft.world.phys.Vec3;

public final class Walker {
    private final Mob mob;
    private final TeamManager manager;
    private long lastPathAt = -100;
    private Vec3 lastPathTo;
    public int failedPaths;

    public Walker(Mob mob, TeamManager manager) {
        this.mob = mob;
        this.manager = manager;
    }

    public boolean walk(Vec3 to, double speed, double reach) {
        return this.walk(to, speed, reach, false);
    }

    boolean walk(Vec3 to, double speed, double reach, boolean shortWay) {
        double dx = to.x - this.mob.getX();
        double dz = to.z - this.mob.getZ();
        if (dx * dx + dz * dz <= reach * reach && Math.abs(to.y - this.mob.getY()) < 2) {
            if (!this.mob.getNavigation().isDone()) {
                this.mob.getNavigation().stop();
            }
            this.failedPaths = 0;
            return true;
        }
        long now = this.manager.level.getGameTime();
        boolean moved = this.lastPathTo == null || this.lastPathTo.distanceToSqr(to) > 1.2;
        boolean stopped = this.mob.getNavigation().isDone();
        if ((moved && now - this.lastPathAt >= 6 || stopped && now - this.lastPathAt >= (shortWay ? 10 + 5L * Math.min(6, this.failedPaths) : 10) || now - this.lastPathAt > 40) && this.manager.mayPlanPath()) {
            this.lastPathAt = now;
            this.lastPathTo = to;
            PathNavigation nav = this.mob.getNavigation();
            if (nav.moveTo(shortWay ? this.path(to, reach < 1.5 ? 0 : 1) : this.manager.findPath(this.mob, BlockPos.containing(to), reach < 1.5 ? 0 : 1), speed)) {
                this.failedPaths = 0;
            } else {
                this.failedPaths++;
            }
        } else if (!stopped) {
            this.mob.getNavigation().setSpeedModifier(speed);
        } else if (dx * dx + dz * dz < 2 * 2 && Math.abs(to.y - this.mob.getY()) < 1 && this.isSafe(to)) {
            this.mob.getMoveControl().setWantedPosition(to.x, to.y, to.z, speed);
        }
        return false;
    }

    private Path path(Vec3 to, int reach) {
        BlockPos goal = BlockPos.containing(to);
        if (this.mob.getNavigation().getClass() != GroundPathNavigation.class || this.mob.isInWater()) {
            return this.manager.findPath(this.mob, goal, reach);
        }
        if (this.isFull(goal)) {
            goal = goal.above();
            if (this.isFull(goal)) {
                return null;
            }
        }
        double far = Math.sqrt(this.mob.distanceToSqr(to));
        BlockPos.MutableBlockPos floor = goal.mutable();
        for (int i = 0; i < 6 && this.manager.level.getBlockState(floor.below()).isAir(); i++) {
            floor.move(0, -1, 0);
        }
        return far > 12 || this.manager.level.getBlockState(floor.below()).isAir()
                ? this.manager.findPath(this.mob, goal, reach) : this.manager.findPath(this.mob, floor.immutable(), reach, (int) (12 + far * 1.5));
    }

    private boolean isFull(BlockPos p) {
        return this.manager.level.getBlockState(p).isCollisionShapeFullBlock(this.manager.level, p);
    }

    private boolean isSafe(Vec3 to) {
        return Compat.isWalkable(this.mob, BlockPos.containing(to.x, to.y + 0.1, to.z));
    }

    public void stop() {
        this.mob.getNavigation().stop();
        this.lastPathTo = null;
    }
}
