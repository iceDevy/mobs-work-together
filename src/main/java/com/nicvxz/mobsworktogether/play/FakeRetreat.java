package com.nicvxz.mobsworktogether.play;

import com.nicvxz.mobsworktogether.team.Member;
import com.nicvxz.mobsworktogether.team.Role;
import com.nicvxz.mobsworktogether.team.Team;
import com.nicvxz.mobsworktogether.team.Voice;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.phys.Vec3;

public final class FakeRetreat extends Play {
    private final Member bait;
    private final List<Member> hidden;
    private final Vec3 start;
    private final Vec3 way;
    private final Vec3 trap;
    private int sprung;

    private FakeRetreat(Team team, Member bait, List<Member> hidden, Vec3 way) {
        super(PlayType.FAKE_RETREAT, team);
        this.bait = bait;
        this.hidden = hidden;
        this.start = team.player.position();
        this.way = way;
        this.trap = this.start.add(way.scale(8));
        this.maxAge = 320;
        this.enlist(bait);
        hidden.forEach(this::enlist);
    }

    static Play plan(Team team) {
        if (!team.isVisible()) {
            return null;
        }
        List<Member> front = team.free(m -> m.role == Role.FRONT && Team.obeys(m.mob) && !m.mob.isBaby() && m.mob.onGround() && m.distanceTo(team.player) < 12);
        if (front.size() < 3) {
            return null;
        }
        Member bait = front.get(0);
        return bait.distanceTo(team.player) > 6 || !bait.sees(team.player) ? null
                : new FakeRetreat(team, bait, new ArrayList<>(front.subList(1, Math.min(4, front.size()))), flatDirection(team.player.position(), bait.mob.position()));
    }

    @Override
    protected void tick() {
        ServerPlayer player = this.player();
        if (this.sprung > 0) {
            if (++this.sprung > 80) {
                this.end();
            }
            return;
        }
        Mob mob = this.bait.mob;
        Vec3 side = new Vec3(-this.way.z, 0, this.way.x);
        for (int i = 0; i < this.hidden.size(); i++) {
            Member m = this.hidden.get(i);
            m.walk(this.trap.add(side.scale(i % 2 == 0 ? 6 : -6)).add(this.way.scale(i > 1 ? 4 : 0)), 1.25, 1.2);
        }
        if (this.age == 1) {
            Voice.call(mob);
        }
        boolean there = this.bait.walk(this.start.add(this.way.scale(13)), this.age < 40 ? 1.35 : 1.05, 1.5);
        if (there || this.age % 50 > 38) {
            this.bait.stopWalking();
            this.bait.lookAt(player);
        }
        double followed = player.position().subtract(this.start).dot(this.way);
        if (this.age > 30 && (followed > 5 || followed > 2.5 && this.bait.distanceTo(player) < 4)) {
            this.sprung = 1;
            this.nowVisible();
            this.team.rush(70);
            for (Member m : this.cast) {
                this.letGo(m);
            }
            this.hidden.forEach(m -> Voice.call(m.mob));
        } else if (this.age > 190) {
            this.beatenBy(player);
            this.end();
        }
    }

    @Override
    protected void lost(Member m, ServerPlayer killer) {
        this.hidden.remove(m);
        if (m == this.bait || this.hidden.isEmpty()) {
            if (killer != null && this.sprung == 0) {
                this.beatenBy(killer);
            }
            this.end();
        }
    }
}
