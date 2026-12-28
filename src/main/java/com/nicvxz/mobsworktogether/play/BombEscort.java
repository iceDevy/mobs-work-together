package com.nicvxz.mobsworktogether.play;

import com.nicvxz.mobsworktogether.team.Member;
import com.nicvxz.mobsworktogether.team.Role;
import com.nicvxz.mobsworktogether.team.Team;
import com.nicvxz.mobsworktogether.team.Voice;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.monster.Creeper;
import net.minecraft.world.phys.Vec3;

public final class BombEscort extends Play {
    private final Member bomb;
    private final List<Member> guards;
    private int together;
    private boolean marching;
    private boolean rushing;
    private int rush;

    private BombEscort(Team team, Member bomb, List<Member> guards) {
        super(PlayType.BOMB_ESCORT, team);
        this.bomb = bomb;
        this.guards = guards;
        this.maxAge = 420;
        this.enlist(bomb);
        guards.forEach(this::enlist);
    }

    static Play plan(Team team) {
        if (!team.isVisible() || team.blockedFor() > 0) {
            return null;
        }
        for (Member bomb : team.free(m -> m.mob instanceof Creeper c && !Team.isLit(c) && Team.obeys(c) && m.distanceTo(team.player) > 7
                && m.distanceTo(team.player) < 24)) {
            List<Member> guards = team.free(m -> m.role == Role.FRONT && !m.mob.isBaby() && Team.obeys(m.mob) && m.mob.distanceToSqr(bomb.mob) < 16 * 16
                    && m.distanceTo(team.player) > 3);
            if (guards.size() >= 2) {
                guards.sort(Comparator.comparingDouble(m -> m.mob.distanceToSqr(bomb.mob)));
                return new BombEscort(team, bomb, new ArrayList<>(guards.subList(0, Math.min(3, guards.size()))));
            }
        }
        return null;
    }

    @Override
    protected void tick() {
        ServerPlayer player = this.player();
        double distance = this.bomb.distanceTo(player);
        if (this.rushing) {
            this.rushIn(distance);
            return;
        }
        if (this.guards.isEmpty() || distance > 30 || this.marching && this.age > 260 && distance > 13) {
            this.end();
            return;
        }
        Vec3 way = flatDirection(this.bomb.mob.position(), this.team.targetPos());
        double base = Math.atan2(way.z, way.x);
        int n = this.guards.size();
        boolean ready = true;
        for (int i = 0; i < n; i++) {
            double a = base + (n == 1 ? 0 : (i / (double) (n - 1) - 0.5) * Math.toRadians(n == 2 ? 56 : 84));
            double r = 1.55;
            Vec3 spot = this.bomb.mob.position().add(Math.cos(a) * r, 0, Math.sin(a) * r);
            if (this.marching) {
                spot = spot.add(way.scale(1.1));
            }
            Member g = this.guards.get(i);
            double off = Math.sqrt(flatSqr(g.mob.position(), spot));
            g.walk(spot, off > 3 ? 1.35 : off > 1.2 ? 1.2 : 1, 0.35);
            g.lookAt(player);
            ready &= off < 1.7;
        }
        this.bomb.lookAt(player);
        if (!this.marching) {
            this.bomb.stopWalking();
            this.together = ready ? this.together + 1 : 0;
            if (this.together > 4) {
                this.marching = true;
                Voice.call(this.guards.get(0).mob);
                this.nowVisible();
            } else if (this.age > 150) {
                this.end();
            }
            return;
        }
        this.bomb.walk(this.team.targetPos(), ready ? 0.96 : 0.7, 2);
        if (distance < 5.2 && this.bomb.sees(player)) {
            this.rushing = true;
            Voice.call(this.guards.get(0).mob);
            double side = 1;
            for (Member g : new ArrayList<>(this.guards)) {
                this.release(g);
                Vec3 out = new Vec3(-way.z, 0, way.x).scale(5 * side).add(way.scale(1.5));
                side = -side;
                g.order(g.mob.position().add(out), 1.35, 1, 30);
            }
            this.guards.clear();
        }
    }

    private void rushIn(double distance) {
        Creeper creeper = (Creeper) this.bomb.mob;
        this.rush++;
        if (this.rush > 90 || distance > 9) {
            creeper.setSwellDir(-1);
            this.end();
            return;
        }
        this.bomb.lookAt(this.player());
        if (distance < 2.9 || Team.isLit(creeper) && distance < 5) {
            this.bomb.stopWalking();
            creeper.setSwellDir(1);
        } else {
            creeper.setSwellDir(-1);
            this.bomb.walk(this.player().position(), 1.35, 1.5);
        }
    }

    @Override
    protected void lost(Member m, ServerPlayer killer) {
        if (m == this.bomb) {
            if (killer != null && (this.marching || this.rushing)) {
                this.beatenBy(killer);
            }
            this.end();
        } else {
            this.guards.remove(m);
        }
    }
}
