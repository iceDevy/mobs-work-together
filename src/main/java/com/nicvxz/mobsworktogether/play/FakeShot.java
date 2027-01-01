package com.nicvxz.mobsworktogether.play;

import com.nicvxz.mobsworktogether.team.Formation;
import com.nicvxz.mobsworktogether.Compat;
import com.nicvxz.mobsworktogether.team.Member;
import com.nicvxz.mobsworktogether.team.Role;
import com.nicvxz.mobsworktogether.team.Team;
import com.nicvxz.mobsworktogether.team.Voice;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.monster.skeleton.AbstractSkeleton;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.item.BowItem;
import net.minecraft.world.item.Items;

public final class FakeShot extends Play {
    private final Member actor;
    private final int fakes;
    private int done;
    private int step;
    private int fired;
    private boolean hit;

    private FakeShot(Team team, Member actor) {
        super(PlayType.FAKE_SHOT, team);
        this.actor = actor;
        this.fakes = 1 + team.level.getRandom().nextInt(2);
        this.maxAge = 260;
        this.enlist(actor);
    }

    static Play plan(Team team) {
        if (!team.isVisible()) {
            return null;
        }
        for (Member m : team.free(m -> m.role == Role.ARCHER && m.mob instanceof AbstractSkeleton && m.mob.isHolding(s -> s.getItem() instanceof BowItem) && Team.obeys(m.mob)
                && m.sees(team.player) && m.distanceTo(team.player) > 5 && m.distanceTo(team.player) < 16
                && !Formation.friendInTheWay(m.mob, m.mob.getEyePosition(), team.player, 0.4))) {
            return new FakeShot(team, m);
        }
        return null;
    }

    @Override
    protected void tick() {
        Mob mob = this.actor.mob;
        ServerPlayer player = this.player();
        this.actor.lookAt(player);
        if (this.fired > 0) {
            if (++this.fired > 30) {
                if (!this.hit) {
                    this.beatenBy(player);
                }
                this.end();
            }
            return;
        }
        this.actor.stopWalking();
        this.step++;
        if (this.done < this.fakes) {
            if (this.step == 1) {
                this.draw(mob);
                this.nowVisible();
            } else if (this.step == 16) {
                mob.stopUsingItem();
                this.sound(mob, Compat.sound("item.crossbow.loading_start"), 0.6F, 1.4F);
                Voice.call(mob);
            } else if (this.step > 30) {
                this.step = 0;
                this.done++;
            }
            return;
        }
        if (this.step < 40 && player.isBlocking() && !mob.isUsingItem()) {
            return;
        }
        if (!mob.isUsingItem()) {
            this.draw(mob);
            this.step = 100;
        } else if (this.step >= 112) {
            mob.stopUsingItem();
            this.fired = 1;
            this.letGo(this.actor);
            if (this.actor.sees(player) && !Formation.friendInTheWay(mob, mob.getEyePosition(), player, 0.1)) {
                ((AbstractSkeleton) mob).performRangedAttack(player, BowItem.getPowerForTime(20));
            }
        }
    }

    private void draw(Mob mob) {
        mob.startUsingItem(ProjectileUtil.getWeaponHoldingHand(mob, Items.BOW));
    }

    @Override
    public void playerHurt(DamageSource source, float amount) {
        this.hit |= this.fired > 0 && source.getEntity() == this.actor.mob;
    }

    @Override
    public void blocked(DamageSource source) {
        if (this.fired > 0 && source.getEntity() == this.actor.mob) {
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
