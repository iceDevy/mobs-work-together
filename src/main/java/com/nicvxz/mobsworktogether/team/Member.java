package com.nicvxz.mobsworktogether.team;

import com.nicvxz.mobsworktogether.Compat;
import com.nicvxz.mobsworktogether.play.Play;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.phys.Vec3;

public final class Member {
    public final Mob mob;
    public final Team team;
    public Role role;
    public Play play;
    public boolean ownWill;
    boolean farSighted;
    final long joinedAt;
    boolean attacker = true;
    long hurtAt = -1000;
    long restUntil;
    int blockedShots;
    int shotsHeld;
    long nextStepBack;
    long waitsUntil;
    long fleesUntil;
    long fuseAt = -1000;
    long passUntil;
    private final TeamGoal goal;
    private Vec3 goTo;
    private double speed;
    private double reach;
    private boolean lookAtTarget;
    private long orderUntil;
    final Walker walker;

    Member(Team team, Mob mob, Role role) {
        this.team = team;
        this.mob = mob;
        this.role = role;
        this.joinedAt = team.now();
        this.goal = new TeamGoal(this);
        this.walker = new Walker(mob, team.manager);
        Compat.goals(mob).addGoal(-1, this.goal);
        ((TeamMob) mob).mobsworktogether$member(this);
    }

    public static Member of(Object mob) {
        return mob instanceof TeamMob t ? t.mobsworktogether$member() : null;
    }

    void leave() {
        this.play = null;
        this.orderUntil = 0;
        if (this.mob.isAlive()) {
            Compat.goals(this.mob).removeGoal(this.goal);
        } else {
            this.team.manager.after(1, () -> Compat.goals(this.mob).removeGoal(this.goal));
        }
        Compat.knowsTheWay(this.mob, false);
        if (((TeamMob) this.mob).mobsworktogether$member() == this) {
            ((TeamMob) this.mob).mobsworktogether$member(null);
        }
    }

    public boolean hasOrders() {
        return this.play != null ? !this.ownWill : this.team.now() < this.orderUntil;
    }

    public void restFromPlays(int ticks) {
        this.restUntil = this.team.now() + ticks;
    }

    public void goAhead() {
        this.waitsUntil = 1;
    }

    public boolean isFree() {
        return this.play == null && this.team.now() >= this.restUntil && !this.mob.isPassenger() && !this.mob.isVehicle() && this.mob.isAlive() && !this.mob.isNoAi();
    }

    public boolean sees(LivingEntity target) {
        return this.mob.getSensing().hasLineOfSight(target);
    }

    public void order(Vec3 to, double speed, double reach, int ticks) {
        this.goTo = to;
        this.speed = speed;
        this.reach = reach;
        this.lookAtTarget = true;
        this.orderUntil = this.team.now() + ticks;
        this.walker.walk(to, speed, reach, true);
    }

    void orderSearch(Vec3 to, double speed, int ticks) {
        this.order(to, speed, 1.5, ticks);
        this.lookAtTarget = false;
    }

    public void clearOrder() {
        this.orderUntil = 0;
    }

    void tickOrder() {
        if (this.play != null || this.team.now() >= this.orderUntil) {
            return;
        }
        this.walker.walk(this.goTo, this.speed, this.reach, true);
        if (this.lookAtTarget && this.team.player != null) {
            this.lookAt(this.team.player);
        }
    }

    public void lookAt(LivingEntity target) {
        this.mob.getLookControl().setLookAt(target, 30, 30);
    }

    public boolean walk(Vec3 to, double speed, double reach) {
        return this.walker.walk(to, speed, reach);
    }

    public void stopWalking() {
        this.walker.stop();
    }

    public int failedPaths() {
        return this.walker.failedPaths;
    }

    public double distanceTo(LivingEntity e) {
        return this.mob.distanceTo(e);
    }
}
