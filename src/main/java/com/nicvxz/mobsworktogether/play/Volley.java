package com.nicvxz.mobsworktogether.play;

import com.nicvxz.mobsworktogether.Compat;
import com.nicvxz.mobsworktogether.team.Formation;
import com.nicvxz.mobsworktogether.team.Member;
import com.nicvxz.mobsworktogether.team.Role;
import com.nicvxz.mobsworktogether.team.Team;
import com.nicvxz.mobsworktogether.team.Voice;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.monster.skeleton.AbstractSkeleton;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.item.BowItem;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.Vec3;

public final class Volley extends Play {
    private final List<Member> shooters;
    private int drawn = -1;
    private int fired = -1;
    private int hits;
    private int blocks;

    private Volley(Team team, List<Member> shooters) {
        super(PlayType.VOLLEY, team);
        this.shooters = shooters;
        this.maxAge = 150;
        shooters.forEach(this::enlist);
    }

    static Play plan(Team team) {
        if (!team.isVisible()) {
            return null;
        }
        List<Member> archers = team.free(m -> m.role == Role.ARCHER && m.mob instanceof AbstractSkeleton && m.mob.isHolding(s -> s.getItem() instanceof BowItem)
                && Team.obeys(m.mob) && m.sees(team.player) && m.distanceTo(team.player) > 4.5 && m.distanceTo(team.player) < 20);
        return archers.size() < 2 ? null : new Volley(team, new ArrayList<>(archers.subList(0, Math.min(6, archers.size()))));
    }

    @Override
    protected void tick() {
        if (this.fired >= 0) {
            if (++this.fired > 34) {
                if (this.hits == 0) {
                    this.beatenBy(this.player());
                }
                this.end();
            }
            return;
        }
        ServerPlayer player = this.player();
        if (this.drawn < 0) {
            boolean clear = true;
            for (Member m : this.shooters) {
                m.lookAt(player);
                if (Formation.friendInTheWay(m.mob, m.mob.getEyePosition(), player, 0.4)) {
                    clear = false;
                    Vec3 spot = Formation.clearSpot(m, m.distanceTo(player));
                    if (spot != null && m.mob.getNavigation().isDone()) {
                        m.walk(spot, 1.25, 1);
                    }
                } else {
                    m.stopWalking();
                }
            }
            if (clear || this.age > 30) {
                this.drawn = 0;
                Voice.call(this.shooters.get(0).mob);
                this.nowVisible();
                for (Member m : this.shooters) {
                    m.stopWalking();
                    m.mob.startUsingItem(ProjectileUtil.getWeaponHoldingHand(m.mob, Items.BOW));
                    this.sound(m.mob, Compat.sound("item.crossbow.loading_middle"), 0.8F, 0.9F);
                }
            }
            return;
        }
        for (Member m : this.shooters) {
            m.lookAt(player);
        }
        if (++this.drawn < 30) {
            return;
        }
        this.fired = 0;
        for (Member m : this.shooters) {
            m.mob.stopUsingItem();
            if (m.sees(player) && !Formation.friendInTheWay(m.mob, m.mob.getEyePosition(), player, 0.1)) {
                ((AbstractSkeleton) m.mob).performRangedAttack(player, BowItem.getPowerForTime(20));
            }
            Compat.swing(m.mob);
            m.ownWill = true;
        }
    }

    private boolean isOurs(DamageSource source) {
        Member m = Member.of(source.getEntity());
        return this.fired >= 0 && source.getDirectEntity() != source.getEntity() && m != null && m.play == this;
    }

    @Override
    public void playerHurt(DamageSource source, float amount) {
        if (this.isOurs(source)) {
            this.hits++;
        }
    }

    @Override
    public void blocked(DamageSource source) {
        if (this.isOurs(source) && ++this.blocks == 1) {
            this.beatenBy(this.player());
        }
    }

    @Override
    protected void lost(Member m, ServerPlayer killer) {
        this.shooters.remove(m);
        if (this.fired < 0 && this.shooters.size() < 2) {
            if (killer != null && this.drawn >= 0) {
                this.beatenBy(killer);
            }
            this.end();
        }
    }
}
