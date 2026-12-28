package com.nicvxz.mobsworktogether.team;

import com.nicvxz.mobsworktogether.Compat;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.navigation.PathNavigation;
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
        if ((moved && now - this.lastPathAt >= 6 || stopped && now - this.lastPathAt >= 10 || now - this.lastPathAt > 40) && this.manager.mayPlanPath()) {
            this.lastPathAt = now;
            this.lastPathTo = to;
            PathNavigation nav = this.mob.getNavigation();
            if (nav.moveTo(this.manager.findPath(this.mob, BlockPos.containing(to), reach < 1.5 ? 0 : 1), speed)) {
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

    private boolean isSafe(Vec3 to) {
        return Compat.isWalkable(this.mob, BlockPos.containing(to.x, to.y + 0.1, to.z));
    }

    public void stop() {
        this.mob.getNavigation().stop();
        this.lastPathTo = null;
    }
}
