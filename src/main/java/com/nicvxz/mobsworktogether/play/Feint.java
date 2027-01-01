package com.nicvxz.mobsworktogether.play;

import com.nicvxz.mobsworktogether.Compat;
import com.nicvxz.mobsworktogether.team.Member;
import com.nicvxz.mobsworktogether.team.Role;
import com.nicvxz.mobsworktogether.team.Team;
import com.nicvxz.mobsworktogether.team.Voice;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.monster.illager.Vindicator;
import net.minecraft.world.entity.monster.zombie.Zombie;
import net.minecraft.world.phys.Vec3;

public final class Feint extends Play {
    private final Member actor;
    private int step;
    private int fakes;
    private boolean real;

    private Feint(Team team, Member actor) {
        super(PlayType.FEINT, team);
        this.actor = actor;
        this.maxAge = 220;
        this.enlist(actor);
    }

    static Play plan(Team team) {
        if (!team.isVisible()) {
            return null;
        }
        for (Member m : team.free(m -> m.role == Role.FRONT && (m.mob instanceof Zombie || m.mob instanceof Vindicator) && Team.obeys(m.mob) && m.mob.onGround()
                && m.distanceTo(team.player) > 2.6 && m.distanceTo(team.player) < 9 && m.sees(team.player) && watches(team.player, m.mob.position(), 0.5))) {
            return new Feint(team, m);
        }
        return null;
    }

    @Override
    protected void tick() {
        Mob mob = this.actor.mob;
        ServerPlayer player = this.player();
        this.actor.lookAt(player);
        if (this.real) {
            if (++this.step > 50) {
                this.end();
            }
            return;
        }
        Vec3 way = flatDirection(mob.position(), player.position());
        if (this.step == 0) {
            if (this.actor.distanceTo(player) > 3.5) {
                this.actor.walk(player.position(), 1.3, 3.2);
                if (this.age > 70 + 60 * this.fakes) {
                    this.end();
                }
                return;
            }
            this.actor.stopWalking();
            this.nowVisible();
            Compat.swing(mob);
            Voice.call(mob);
            if (mob.onGround()) {
                push(mob, new Vec3(way.x * 0.16, 0.2, way.z * 0.16));
            }
            this.fakes++;
        } else if (this.step == 7) {
            push(mob, new Vec3(way.x * -0.5, 0.22, way.z * -0.5));
        } else if (this.step > 3 && (swung(player) || this.step > 12 && player.isBlocking())) {
            this.real = true;
            this.step = 0;
            if (this.actor.distanceTo(player) < 6 && !player.isBlocking()) {
                push(mob, new Vec3(way.x * 0.62, 0.26, way.z * 0.62));
            }
            Compat.swing(mob);
            this.letGo(this.actor);
            return;
        } else if (this.step > 30) {
            if (this.fakes >= 2) {
                this.beatenBy(player);
                this.end();
                return;
            }
            this.step = -1;
        }
        this.step++;
    }

    @Override
    public void hurt(Member m, DamageSource source, float amount) {
        ServerPlayer by = playerBehind(source);
        if (!this.real && this.fakes > 0 && by != null && m.mob.isAlive()) {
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
