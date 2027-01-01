package com.nicvxz.mobsworktogether.wild;

import com.nicvxz.mobsworktogether.Compat;
import com.nicvxz.mobsworktogether.team.TeamManager;
import com.nicvxz.mobsworktogether.team.TeamMob;
import com.nicvxz.mobsworktogether.team.Walker;
import java.util.EnumSet;
import java.util.function.BooleanSupplier;
import java.util.function.LongPredicate;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.animal.golem.AbstractGolem;
import net.minecraft.world.entity.npc.villager.AbstractVillager;
import net.minecraft.world.phys.Vec3;

final class Errand extends Goal {
    final Mob mob;
    LivingEntity follow;
    Vec3 to;
    double speed;
    double reach;
    Runnable arrive;
    Runnable over;
    boolean flight;
    boolean idle;
    LongPredicate act;
    BooleanSupplier peace;
    final long until;
    private final Walker walker;
    private final boolean brain;

    Errand(Mob mob, TeamManager manager, int ticks) {
        this.mob = mob;
        this.walker = new Walker(mob, manager);
        this.until = manager.level.getGameTime() + ticks;
        this.brain = mob instanceof AbstractVillager || !Compat.hasNoBrain(mob);
        this.setFlags(EnumSet.of(Goal.Flag.MOVE, Goal.Flag.LOOK));
    }

    void begin() {
        if (this.brain) {
            ((TeamMob) this.mob).mobsworktogether$busyUntil(this.until);
            this.mob.getNavigation().stop();
        } else {
            Compat.goals(this.mob).addGoal(-1, this);
        }
    }

    boolean run(long now) {
        if (now >= this.until || !this.mob.isAlive() || this.mob.isRemoved() || this.follow != null && !this.follow.isAlive() || this.walker.failedPaths > 4) {
            return false;
        }
        if (this.brain && !this.flight && this.mob.hurtTime > 0 || this.mob instanceof AbstractGolem && this.mob.getTarget() != null) {
            return false;
        }
        if (this.peace != null && !this.peace.getAsBoolean()) {
            return false;
        }
        if (this.act != null) {
            return this.act.test(now);
        }
        Vec3 goal = this.follow != null ? this.follow.position() : this.to;
        if (this.walker.walk(goal, this.speed, this.reach) && this.arrive != null) {
            this.arrive.run();
            return false;
        }
        if (this.follow != null) {
            this.mob.getLookControl().setLookAt(this.follow, 30, 30);
        }
        return true;
    }

    boolean go(Vec3 to, double speed, double reach) {
        return this.walker.walk(to, speed, reach);
    }

    boolean failed() {
        return this.walker.failedPaths > 2;
    }

    void stand() {
        if (!this.mob.getNavigation().isDone()) {
            this.walker.stop();
        }
    }

    void finish() {
        if (this.brain) {
            ((TeamMob) this.mob).mobsworktogether$busyUntil(0);
        } else {
            Compat.goals(this.mob).removeGoal(this);
        }
        if (this.mob.isAlive()) {
            this.mob.getNavigation().stop();
        }
        if (this.over != null) {
            this.over.run();
        }
    }

    @Override
    public boolean canUse() {
        return true;
    }
}
