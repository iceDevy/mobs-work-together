package com.nicvxz.mobsworktogether.play;

import com.nicvxz.mobsworktogether.Compat;
import com.nicvxz.mobsworktogether.team.Member;
import com.nicvxz.mobsworktogether.team.Role;
import com.nicvxz.mobsworktogether.team.Team;
import com.nicvxz.mobsworktogether.team.Voice;
import com.nicvxz.mobsworktogether.team.Formation;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.monster.CrossbowAttackMob;
import net.minecraft.world.entity.monster.illager.Pillager;
import net.minecraft.world.entity.monster.piglin.Piglin;
import net.minecraft.world.item.CrossbowItem;
import net.minecraft.world.phys.Vec3;

public final class FiringLine extends Play {
    private static final double GAP = 1.7;
    private final List<Member> line;
    private final Vec3 middle;
    private final Vec3 side;
    private int ready = -1;
    private int shot;
    private int after;
    private int hits;
    private int blocks;

    private FiringLine(Team team, List<Member> line) {
        super(PlayType.FIRING_LINE, team);
        Vec3 here = Vec3.ZERO;
        for (Member m : line) {
            here = here.add(m.mob.position());
        }
        this.middle = here.scale(1.0 / line.size());
        Vec3 way = flatDirection(this.middle, team.player.position());
        this.side = new Vec3(-way.z, 0, way.x);
        line.sort(Comparator.comparingDouble(m -> m.mob.position().subtract(this.middle).dot(this.side)));
        this.line = line;
        this.maxAge = 260;
        line.forEach(this::enlist);
    }

    static Play plan(Team team) {
        if (!team.isVisible()) {
            return null;
        }
        List<Member> all = team.free(m -> (m.mob instanceof Pillager && Team.obeys(m.mob) || m.mob instanceof Piglin && m.mob.getTarget() == team.player) && m.mob.getMainHandItem().getItem() instanceof CrossbowItem
                && m.distanceTo(team.player) > 5 && m.distanceTo(team.player) < 20 && m.sees(team.player));
        if (!all.isEmpty()) {
            Member first = all.get(0);
            all.removeIf(m -> m.mob.getType() != first.mob.getType());
        }
        return all.size() < 3 ? null : new FiringLine(team, new ArrayList<>(all.subList(0, Math.min(6, all.size()))));
    }

    @Override
    protected void tick() {
        ServerPlayer player = this.player();
        if (this.ready < 0) {
            int there = 0;
            for (int i = 0; i < this.line.size(); i++) {
                Member m = this.line.get(i);
                m.lookAt(player);
                there += m.walk(this.middle.add(this.side.scale((i - (this.line.size() - 1) / 2.0) * GAP)), 1.2, 0.7) ? 1 : 0;
            }
            if (there == this.line.size() || this.age > 70) {
                this.ready = 0;
                Voice.call(this.line.get(this.line.size() / 2).mob);
                this.nowVisible();
                for (Member m : this.line) {
                    m.stopWalking();
                    ((CrossbowAttackMob) m.mob).setChargingCrossbow(true);
                    this.sound(m.mob, Compat.sound("item.crossbow.loading_middle"), 1, 1);
                }
            }
            return;
        }
        for (Member m : this.line) {
            m.lookAt(player);
        }
        this.ready++;
        if (this.ready == 28) {
            for (Member m : this.line) {
                ((CrossbowAttackMob) m.mob).setChargingCrossbow(false);
                Compat.load(m.mob.getMainHandItem());
                this.sound(m.mob, Compat.sound("item.crossbow.loading_end"), 1, 1);
            }
        } else if (this.ready > 36 && this.shot < this.line.size()) {
            if ((this.ready - 37) % 7 == 0) {
                Member m = this.line.get(this.shot++);
                if (m.mob.getTarget() == null) {
                    m.mob.setTarget(player);
                }
                if (m.mob.getTarget() != null && m.sees(player) && !Formation.friendInTheWay(m.mob, m.mob.getEyePosition(), player, 0.1)) {
                    ((CrossbowAttackMob) m.mob).performRangedAttack(player, 1);
                }
            }
        } else if (this.shot >= this.line.size() && ++this.after > 26) {
            if (this.hits == 0) {
                this.beatenBy(player);
            }
            this.end();
        }
    }

    private boolean isOurs(DamageSource source) {
        Member m = Member.of(source.getEntity());
        return this.shot > 0 && source.getDirectEntity() != source.getEntity() && m != null && m.play == this;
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
        int at = this.line.indexOf(m);
        this.line.remove(m);
        if (at >= 0 && at < this.shot) {
            this.shot--;
        }
        if (this.line.size() < 2) {
            if (killer != null && this.wasSeen()) {
                this.beatenBy(killer);
            }
            this.end();
        }
    }

    @Override
    protected void cleanUp() {
        for (Member m : this.line) {
            ((CrossbowAttackMob) m.mob).setChargingCrossbow(false);
        }
    }
}
