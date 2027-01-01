package com.nicvxz.mobsworktogether.play;

import com.nicvxz.mobsworktogether.team.Member;
import com.nicvxz.mobsworktogether.team.Team;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.monster.Creeper;
import net.minecraft.world.phys.Vec3;

public final class FakeFuse extends Play {
    private final Member actor;
    private final Creeper creeper;
    private final int fakes;
    private int done;
    private int step;

    private FakeFuse(Team team, Member actor) {
        super(PlayType.FAKE_FUSE, team);
        this.actor = actor;
        this.creeper = (Creeper) actor.mob;
        this.fakes = 1 + team.level.getRandom().nextInt(2);
        this.maxAge = 320;
        this.enlist(actor);
    }

    static Play plan(Team team) {
        if (!team.isVisible()) {
            return null;
        }
        for (Member m : team.free(m -> m.mob instanceof Creeper && !Team.isLit(m.mob) && Team.obeys(m.mob) && m.mob.onGround() && !m.mob.isInWater()
                && m.distanceTo(team.player) > 3 && m.distanceTo(team.player) < 12 && m.sees(team.player))) {
            return new FakeFuse(team, m);
        }
        return null;
    }

    @Override
    protected void tick() {
        ServerPlayer player = this.player();
        this.actor.lookAt(player);
        if (this.done >= this.fakes) {
            if (++this.step > 20) {
                this.letGo(this.actor);
            }
            if (this.step > 140) {
                this.end();
            }
            return;
        }
        if (this.step == 0) {
            if (this.actor.distanceTo(player) > 3.4) {
                this.actor.walk(player.position(), 1.25, 3.1);
                if (this.age > 110 + 90 * this.done) {
                    this.end();
                }
                return;
            }
            this.actor.stopWalking();
            this.nowVisible();
        }
        if (++this.step <= 15) {
            this.creeper.setSwellDir(1);
        } else if (this.step == 16) {
            this.creeper.setSwellDir(-1);
            Vec3 away = flatDirection(player.position(), this.creeper.position());
            push(this.creeper, new Vec3(away.x * 0.55, 0.28, away.z * 0.55));
        } else if (this.step > 46) {
            this.step = 0;
            this.done++;
        }
    }

    @Override
    public void hurt(Member m, DamageSource source, float amount) {
        ServerPlayer by = playerBehind(source);
        if (by != null && this.step > 0 && m.mob.isAlive()) {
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

    @Override
    protected void cleanUp() {
        if (!this.actor.ownWill && this.creeper.isAlive()) {
            this.creeper.setSwellDir(-1);
        }
    }
}
