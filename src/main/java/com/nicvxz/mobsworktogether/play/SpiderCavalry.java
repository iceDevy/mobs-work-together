package com.nicvxz.mobsworktogether.play;

import com.nicvxz.mobsworktogether.Compat;
import com.nicvxz.mobsworktogether.team.Member;
import com.nicvxz.mobsworktogether.team.Role;
import com.nicvxz.mobsworktogether.team.Team;
import com.nicvxz.mobsworktogether.team.Voice;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.monster.skeleton.AbstractSkeleton;
import net.minecraft.world.entity.monster.spider.CaveSpider;

public final class SpiderCavalry extends Play {
    private final Member rider;
    private final Member spider;
    private boolean riding;

    private SpiderCavalry(Team team, Member rider, Member spider) {
        super(PlayType.SPIDER_CAVALRY, team);
        this.rider = rider;
        this.spider = spider;
        this.maxAge = 1300;
        this.enlist(rider);
        this.enlist(spider);
    }

    static Play plan(Team team) {
        for (Member r : team.free(m -> m.role == Role.ARCHER && m.mob instanceof AbstractSkeleton && Team.obeys(m.mob) && m.mob.onGround()
                && m.distanceTo(team.player) > 6 && m.distanceTo(team.player) < 26)) {
            for (Member s : team.free(m -> m.role == Role.SPIDER && !(m.mob instanceof CaveSpider) && Team.obeys(m.mob) && m.mob.distanceToSqr(r.mob) < 17 * 17)) {
                return new SpiderCavalry(team, r, s);
            }
        }
        return null;
    }

    @Override
    protected void tick() {
        if (!this.riding) {
            if (this.age > 120) {
                this.end();
                return;
            }
            this.rider.walk(this.spider.mob.position(), 1.25, 1.2);
            if (this.spider.mob.distanceToSqr(this.rider.mob) > 9) {
                this.spider.walk(this.rider.mob.position(), 1.1, 1.4);
            } else {
                this.spider.stopWalking();
            }
            if (this.spider.mob.distanceToSqr(this.rider.mob) < 2.2 * 2.2) {
                this.rider.stopWalking();
                this.mount(this.rider.mob, this.spider.mob);
                this.riding = this.rider.mob.isPassenger();
                this.rider.ownWill = true;
                this.spider.ownWill = true;
                Voice.call(this.rider.mob);
                this.sound(this.spider.mob, Compat.sound("entity.horse.saddle"), 0.9F, 1.1F);
                this.nowVisible();
            }
        } else if (!this.rider.mob.isPassenger()) {
            this.end();
        }
    }

    @Override
    protected void lost(Member m, ServerPlayer killer) {
        if (this.riding && killer != null) {
            this.beatenBy(killer);
        }
        this.end();
    }

    @Override
    protected void cleanUp() {
        dismount(this.rider.mob);
    }
}
