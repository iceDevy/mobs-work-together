package com.nicvxz.mobsworktogether.team;

import java.util.EnumSet;
import net.minecraft.world.entity.ai.goal.Goal;

final class TeamGoal extends Goal {
    private final Member member;

    TeamGoal(Member member) {
        this.member = member;
        this.setFlags(EnumSet.of(Goal.Flag.MOVE, Goal.Flag.LOOK));
    }

    @Override
    public boolean canUse() {
        return this.member.hasOrders();
    }

    @Override
    public void start() {
        this.member.mob.setAggressive(true);
    }

    @Override
    public void stop() {
        if (this.member.hasOrders()) {
            return;
        }
        this.member.mob.getNavigation().stop();
        this.member.mob.stopUsingItem();
        if (this.member.mob.getTarget() == null) {
            this.member.mob.setAggressive(false);
        }
    }
}
