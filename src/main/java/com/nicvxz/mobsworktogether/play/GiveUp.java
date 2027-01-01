package com.nicvxz.mobsworktogether.play;

import com.nicvxz.mobsworktogether.team.Member;
import com.nicvxz.mobsworktogether.team.Role;
import com.nicvxz.mobsworktogether.team.Team;
import com.nicvxz.mobsworktogether.team.Voice;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.phys.Vec3;

public final class GiveUp extends Play {
    private final List<Member> actors;
    private int back;

    private GiveUp(Team team, List<Member> actors) {
        super(PlayType.GIVE_UP, team);
        this.actors = actors;
        this.maxAge = 300;
        actors.forEach(this::enlist);
    }

    static Play plan(Team team) {
        if (!team.isVisible()) {
            return null;
        }
        List<Member> front = team.free(m -> m.role == Role.FRONT && Team.obeys(m.mob) && m.mob.onGround() && m.distanceTo(team.player) > 4 && m.distanceTo(team.player) < 14
                && m.sees(team.player) && watches(team.player, m.mob.position(), 0.3));
        return front.isEmpty() || front.size() < team.byDistance(m -> m.role == Role.FRONT && m.distanceTo(team.player) < 14).size() ? null
                : new GiveUp(team, new ArrayList<>(front.subList(0, Math.min(4, front.size()))));
    }

    @Override
    protected void tick() {
        ServerPlayer player = this.player();
        if (this.back > 0) {
            boolean close = ++this.back > 120;
            for (Member m : this.actors) {
                if (!m.ownWill) {
                    m.lookAt(player);
                    m.walk(player.position(), 1.5, 2.2);
                    if (m.distanceTo(player) < 2.6) {
                        this.letGo(m);
                    }
                }
                close |= m.ownWill && this.back > 60;
            }
            if (close) {
                this.end();
            }
            return;
        }
        boolean watched = false;
        for (Member m : this.actors) {
            Mob mob = m.mob;
            mob.setAggressive(false);
            mob.ambientSoundTime = Math.min(mob.ambientSoundTime, 0);
            watched |= watches(player, mob.position(), 0.35);
            if (this.age > 12) {
                m.walk(mob.position().add(flatDirection(player.position(), mob.position()).scale(5)), 0.8, 1);
            } else {
                m.stopWalking();
            }
        }
        if (this.age > 40 && !watched) {
            this.back = 1;
            this.nowVisible();
        } else if (this.age > 170) {
            this.beatenBy(player);
            this.end();
        }
    }

    @Override
    public void hurt(Member m, DamageSource source, float amount) {
        ServerPlayer by = playerBehind(source);
        if (by != null && this.back == 0) {
            if (this.age > 12) {
                this.beatenBy(by);
            }
            this.end();
        }
    }

    @Override
    protected void lost(Member m, ServerPlayer killer) {
        this.actors.remove(m);
        if (this.actors.isEmpty()) {
            if (killer != null) {
                this.beatenBy(killer);
            }
            this.end();
        }
    }
}
