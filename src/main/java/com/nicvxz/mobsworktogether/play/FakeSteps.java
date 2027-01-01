package com.nicvxz.mobsworktogether.play;

import com.nicvxz.mobsworktogether.Compat;
import com.nicvxz.mobsworktogether.team.Member;
import com.nicvxz.mobsworktogether.team.Role;
import com.nicvxz.mobsworktogether.team.Team;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.monster.zombie.Zombie;
import net.minecraft.world.phys.Vec3;

public final class FakeSteps extends Play {
    private final Member actor;
    private final Vec3 look;
    private int steps;
    private int rush;

    private FakeSteps(Team team, Member actor) {
        super(PlayType.FAKE_STEPS, team);
        this.actor = actor;
        this.look = flatDirection(team.player.position(), actor.mob.position());
        this.maxAge = 220;
        this.enlist(actor);
    }

    static Play plan(Team team) {
        if (!team.isVisible()) {
            return null;
        }
        for (Member m : team.free(m -> m.role == Role.FRONT && m.mob instanceof Zombie && Team.obeys(m.mob) && m.mob.onGround() && m.sees(team.player)
                && m.distanceTo(team.player) > 4.5 && m.distanceTo(team.player) < 13 && watches(team.player, m.mob.position(), 0.5))) {
            return new FakeSteps(team, m);
        }
        return null;
    }

    @Override
    protected void tick() {
        ServerPlayer player = this.player();
        this.actor.lookAt(player);
        if (this.rush > 0) {
            if (!this.actor.ownWill) {
                this.actor.walk(player.position(), 1.6, 1.8);
                if (this.actor.distanceTo(player) < 2.4) {
                    this.letGo(this.actor);
                }
            }
            if (++this.rush > 90) {
                this.end();
            }
            return;
        }
        if (this.actor.distanceTo(player) > 5) {
            this.actor.walk(player.position(), 0.75, 4.6);
        } else {
            this.actor.stopWalking();
        }
        if (this.age == 10) {
            Compat.swing(this.actor.mob);
        }
        if (this.age >= 18 && this.age % 7 == 0 && this.steps < 7) {
            double far = 5.2 - 0.5 * this.steps++;
            Vec3 at = player.position().subtract(this.look.scale(far));
            this.level.playSound(null, at.x, at.y, at.z, Compat.sound("entity.zombie.step"), player.getSoundSource(), 0.9F, 0.9F + this.random().nextFloat() * 0.2F);
            if (this.steps == 6) {
                this.level.playSound(null, at.x, at.y, at.z, Compat.sound("entity.zombie.ambient"), player.getSoundSource(), 0.8F, 1);
            }
        }
        if (this.steps > 1 && !watches(player, this.actor.mob.position(), 0)) {
            this.rush = 1;
            this.nowVisible();
        } else if (this.age > 110) {
            this.beatenBy(player);
            this.end();
        }
    }

    @Override
    public void hurt(Member m, DamageSource source, float amount) {
        ServerPlayer by = playerBehind(source);
        if (by != null && this.rush == 0 && this.steps > 0 && m.mob.isAlive()) {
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
