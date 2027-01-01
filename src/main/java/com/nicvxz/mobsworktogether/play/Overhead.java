package com.nicvxz.mobsworktogether.play;

import com.nicvxz.mobsworktogether.Compat;
import com.nicvxz.mobsworktogether.team.Member;
import com.nicvxz.mobsworktogether.team.Team;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.monster.spider.Spider;
import net.minecraft.world.phys.Vec3;

public final class Overhead extends Play {
    private final Member actor;
    private int step;
    private boolean bit;

    private Overhead(Team team, Member actor) {
        super(PlayType.OVERHEAD, team);
        this.actor = actor;
        this.maxAge = 170;
        this.enlist(actor);
    }

    static Play plan(Team team) {
        if (!team.isVisible()) {
            return null;
        }
        for (Member m : team.free(m -> m.mob instanceof Spider && Team.obeys(m.mob) && m.mob.onGround() && !m.mob.isInWater() && m.sees(team.player)
                && m.distanceTo(team.player) > 2.5 && m.distanceTo(team.player) < 9 && Math.abs(m.mob.getY() - team.player.getY()) < 1.5
                && roomAbove(team, team.player.position()) && roomAbove(team, m.mob.position()))) {
            return new Overhead(team, m);
        }
        return null;
    }

    private static boolean roomAbove(Team team, Vec3 at) {
        BlockPos p = BlockPos.containing(at);
        for (int i = 2; i < 5; i++) {
            if (!team.level.getBlockState(p.above(i)).getCollisionShape(team.level, p.above(i)).isEmpty()) {
                return false;
            }
        }
        return true;
    }

    @Override
    protected void tick() {
        Mob mob = this.actor.mob;
        ServerPlayer player = this.player();
        this.actor.lookAt(player);
        if (this.step == 0) {
            if (this.actor.distanceTo(player) > 4.6) {
                this.actor.walk(player.position(), 1.2, 4.2);
                if (this.age > 60) {
                    this.end();
                }
                return;
            }
            if (!mob.onGround()) {
                return;
            }
            this.actor.stopWalking();
            this.nowVisible();
            this.sound(mob, Compat.sound("entity.spider.hurt"), 1, 0.6F);
        } else if (this.step == 12) {
            Vec3 to = player.position().add(flatDirection(mob.position(), player.position()).scale(2.6));
            if (!Compat.isWalkable(mob, BlockPos.containing(to.x, to.y + 0.1, to.z))) {
                this.end();
                return;
            }
            push(mob, toss(mob.position(), to, 19));
        } else if (this.step == 33) {
            this.letGo(this.actor);
        } else if (this.step > 75) {
            this.end();
            return;
        }
        this.step++;
    }

    @Override
    public void playerHurt(DamageSource source, float amount) {
        this.bit |= source.getEntity() == this.actor.mob;
    }

    @Override
    public void hurt(Member m, DamageSource source, float amount) {
        ServerPlayer by = playerBehind(source);
        if (by != null && this.step > 0 && !this.bit && m.mob.isAlive()) {
            this.beatenBy(by);
            this.end();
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
