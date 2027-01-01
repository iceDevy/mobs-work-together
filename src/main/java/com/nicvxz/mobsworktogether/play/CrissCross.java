package com.nicvxz.mobsworktogether.play;

import com.nicvxz.mobsworktogether.Compat;
import com.nicvxz.mobsworktogether.team.Member;
import com.nicvxz.mobsworktogether.team.Role;
import com.nicvxz.mobsworktogether.team.Team;
import com.nicvxz.mobsworktogether.team.Voice;
import java.util.List;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.monster.zombie.Zombie;
import net.minecraft.world.phys.Vec3;

public final class CrissCross extends Play {
    private final Member one;
    private final Member two;
    private int swaps;
    private int until;
    private Vec3 first;
    private Vec3 second;

    private CrissCross(Team team, Member one, Member two) {
        super(PlayType.CRISS_CROSS, team);
        this.one = one;
        this.two = two;
        this.maxAge = 200;
        this.enlist(one);
        this.enlist(two);
    }

    static Play plan(Team team) {
        if (!team.isVisible()) {
            return null;
        }
        List<Member> pair = team.free(m -> m.role == Role.FRONT && m.mob instanceof Zombie && Team.obeys(m.mob) && m.mob.onGround()
                && m.distanceTo(team.player) > 4 && m.distanceTo(team.player) < 12 && m.sees(team.player));
        for (int i = 1; i < pair.size(); i++) {
            if (pair.get(0).distanceTo(pair.get(i).mob) < 8) {
                return new CrissCross(team, pair.get(0), pair.get(i));
            }
        }
        return null;
    }

    @Override
    protected void tick() {
        ServerPlayer player = this.player();
        if (this.swaps > 3) {
            if (this.age > this.until + 50) {
                this.end();
            }
            return;
        }
        if (this.age > this.until || this.first == null || flatSqr(this.one.mob.position(), this.first) < 1 && flatSqr(this.two.mob.position(), this.second) < 1) {
            if (++this.swaps > 3) {
                this.until = this.age;
                this.letGo(this.one);
                this.letGo(this.two);
                return;
            }
            Vec3 middle = this.one.mob.position().add(this.two.mob.position()).scale(0.5);
            Vec3 way = flatDirection(player.position(), middle);
            Vec3 across = new Vec3(-way.z, 0, way.x);
            double at = across.dot(this.one.mob.position().subtract(this.two.mob.position())) > 0 ? -2.6 : 2.6;
            double near = Math.max(2.6, 5.6 - this.swaps * 1.2);
            this.first = player.position().add(way.scale(near)).add(across.scale(at));
            this.second = player.position().add(way.scale(near + 0.9)).subtract(across.scale(at));
            this.until = this.age + 26;
            this.nowVisible();
            if (this.swaps == 1) {
                Voice.call(this.one.mob);
            }
        }
        this.one.walk(this.first, 1.55, 0.7);
        this.two.walk(this.second, 1.55, 0.7);
        this.one.lookAt(player);
        this.two.lookAt(player);
    }

    @Override
    public void hurt(Member m, DamageSource source, float amount) {
        ServerPlayer by = playerBehind(source);
        if (by != null && this.swaps > 0 && this.swaps <= 3) {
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
