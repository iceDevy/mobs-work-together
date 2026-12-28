package com.nicvxz.mobsworktogether.play;

import com.nicvxz.mobsworktogether.Compat;
import com.nicvxz.mobsworktogether.team.Member;
import com.nicvxz.mobsworktogether.team.Role;
import com.nicvxz.mobsworktogether.team.Team;
import com.nicvxz.mobsworktogether.team.TeamManager;
import com.nicvxz.mobsworktogether.team.Voice;
import java.util.List;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Mob;

public final class GetHelp extends Play {
    private final Member runner;
    private Mob friend;

    private GetHelp(Team team, Member runner, Mob friend) {
        super(PlayType.GET_HELP, team);
        this.runner = runner;
        this.friend = friend;
        this.maxAge = 520;
        this.enlist(runner);
    }

    static Play plan(Team team) {
        for (Member m : team.free(m -> (m.role == Role.FRONT || m.role == Role.ARCHER || m.role == Role.SPIDER) && Team.obeys(m.mob) && m.mob.onGround())) {
            Mob friend = nearestFriend(team, m.mob);
            if (friend != null) {
                return new GetHelp(team, m, friend);
            }
        }
        return null;
    }

    private static Mob nearestFriend(Team team, Mob runner) {
        for (Mob f : team.friendsFarAway(runner, 44)) {
            if (f.distanceToSqr(team.player) > 13 * 13 && f.distanceToSqr(runner) > 7 * 7) {
                return f;
            }
        }
        return null;
    }

    @Override
    public String toString() {
        return "runner " + this.runner.mob.position() + " friend " + (this.friend == null ? null : this.friend.position()) + " age " + this.age + " failed " + this.runner.failedPaths();
    }

    @Override
    protected void tick() {
        Mob mob = this.runner.mob;
        if (this.age == 1) {
            Voice.call(mob);
            this.nowVisible();
        }
        if (!this.friend.isAlive() || this.friend.isRemoved() || this.friend.getTarget() != null) {
            this.friend = nearestFriend(this.team, mob);
            if (this.friend == null) {
                this.end();
                return;
            }
        }
        this.runner.walk(this.friend.position(), 1.3, 2.5);
        if (this.runner.failedPaths() > 5) {
            this.end();
            return;
        }
        if (mob.distanceToSqr(this.friend) < 6 * 6) {
            int left = Math.max(2, (int) Math.round(4 * TeamManager.crowd(this.level.getDifficulty())));
            List<Mob> friends = this.team.idleFriends(mob, 16);
            Voice.call(mob);
            Compat.swing(mob);
            for (Mob f : friends) {
                if (left-- <= 0) {
                    break;
                }
                this.team.recruit(f, 12 + this.random().nextInt(14));
            }
            mob.setTarget(this.player());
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
