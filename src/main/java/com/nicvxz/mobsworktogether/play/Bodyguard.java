package com.nicvxz.mobsworktogether.play;

import com.nicvxz.mobsworktogether.Compat;
import com.nicvxz.mobsworktogether.team.Member;
import com.nicvxz.mobsworktogether.team.Role;
import com.nicvxz.mobsworktogether.team.Team;
import com.nicvxz.mobsworktogether.team.Voice;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.monster.Witch;
import net.minecraft.world.entity.monster.illager.Evoker;
import net.minecraft.world.entity.monster.illager.Pillager;
import net.minecraft.world.entity.monster.illager.Vindicator;
import net.minecraft.world.phys.Vec3;

public final class Bodyguard extends Play {
    private final Member boss;
    private final List<Member> guards;

    private Bodyguard(Team team, Member boss, List<Member> guards) {
        super(PlayType.BODYGUARD, team);
        this.boss = boss;
        this.guards = guards;
        this.maxAge = 360;
        this.enlist(boss);
        boss.ownWill = true;
        guards.forEach(this::enlist);
    }

    private static int worth(Member m) {
        return m.mob instanceof Evoker ? 3 : m.mob instanceof Witch ? 2 : m.mob instanceof Pillager && m.role == Role.ARCHER ? 1 : 0;
    }

    static Play plan(Team team) {
        ServerPlayer player = team.player;
        Member boss = null;
        for (Member m : team.free(m -> worth(m) > 0 && Team.obeys(m.mob) && m.distanceTo(player) > 6 && m.distanceTo(player) < 24)) {
            if (boss == null || worth(m) > worth(boss)) {
                boss = m;
            }
        }
        if (boss == null) {
            return null;
        }
        Member vip = boss;
        List<Member> guards = team.free(m -> m.mob instanceof Vindicator && Team.obeys(m.mob) && m.distanceTo(player) > 4 && m.mob.distanceToSqr(vip.mob) < 16 * 16);
        return guards.isEmpty() ? null : new Bodyguard(team, vip, new ArrayList<>(guards.subList(0, Math.min(2, guards.size()))));
    }

    @Override
    protected void tick() {
        ServerPlayer player = this.player();
        if (this.age == 1) {
            Voice.call(this.boss.mob);
        }
        Vec3 line = flatDirection(this.boss.mob.position(), player.position());
        int near = 0;
        for (int i = 0; i < this.guards.size(); i++) {
            Member g = this.guards.get(i);
            if (g.distanceTo(player) < 3.6) {
                g.ownWill = true;
                continue;
            }
            g.ownWill = false;
            double side = this.guards.size() == 1 ? 0 : i == 0 ? -0.8 : 0.8;
            Vec3 spot = this.boss.mob.position().add(line.scale(2)).add(-line.z * side, 0, line.x * side);
            if (g.walk(spot, 1.2, 0.9)) {
                near++;
            }
            g.lookAt(player);
        }
        if (near > 0) {
            this.nowVisible();
        }
        if (this.boss.distanceTo(player) < 4) {
            this.team.rush(40);
            this.end();
        }
    }

    @Override
    protected void lost(Member m, ServerPlayer killer) {
        this.guards.remove(m);
        if (m == this.boss || this.guards.isEmpty()) {
            if (killer != null && this.wasSeen()) {
                this.beatenBy(killer);
            }
            this.end();
        }
    }
}
