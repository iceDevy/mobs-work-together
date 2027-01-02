package com.nicvxz.mobsworktogether.play;

import com.nicvxz.mobsworktogether.Compat;
import com.nicvxz.mobsworktogether.team.Instinct;
import com.nicvxz.mobsworktogether.team.Member;
import com.nicvxz.mobsworktogether.team.Role;
import com.nicvxz.mobsworktogether.team.Team;
import com.nicvxz.mobsworktogether.team.Voice;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.monster.hoglin.Hoglin;
import net.minecraft.world.entity.monster.piglin.Piglin;

public final class HogRider extends Play {
    private final Member rider;
    private final Member hog;
    private boolean riding;
    private int lost;

    private HogRider(Team team, Member rider, Member hog) {
        super(PlayType.HOG_RIDER, team);
        this.rider = rider;
        this.hog = hog;
        this.maxAge = 1100;
        this.enlist(rider);
        this.enlist(hog);
    }

    static Play plan(Team team) {
        for (Member r : team.free(m -> m.role == Role.ARCHER && m.mob instanceof Piglin && !m.mob.isBaby() && m.mob.onGround() && Instinct.target(m.mob) == team.player
                && m.distanceTo(team.player) > 5 && m.distanceTo(team.player) < 24)) {
            for (Member h : team.free(m -> m.mob instanceof Hoglin && !m.mob.isBaby() && Instinct.target(m.mob) == team.player && m.mob.distanceToSqr(r.mob) < 15 * 15)) {
                return new HogRider(team, r, h);
            }
        }
        return null;
    }

    @Override
    protected void tick() {
        if (this.riding) {
            this.lost = this.rider.mob.getTarget() == null ? this.lost + 1 : 0;
            if (this.lost % 5 == 1) {
                Instinct.hunt(this.rider.mob, this.player());
            }
            if (!this.rider.mob.isPassenger() || this.lost > 60) {
                this.end();
            }
            return;
        }
        if (this.age > 110) {
            this.end();
            return;
        }
        double apart = this.hog.mob.distanceToSqr(this.rider.mob);
        if (apart < 5 * 5) {
            this.rider.walk(this.hog.mob.position(), 1.1, 1.3);
        } else {
            this.rider.stopWalking();
            this.rider.lookAt(this.player());
        }
        if (apart > 6) {
            this.hog.walk(this.rider.mob.position(), 1.15, 1.6);
        } else {
            this.hog.stopWalking();
        }
        if (apart < 2.6 * 2.6) {
            this.rider.stopWalking();
            this.mount(this.rider.mob, this.hog.mob);
            this.riding = this.rider.mob.isPassenger();
            this.letGo(this.rider);
            this.letGo(this.hog);
            Voice.call(this.rider.mob);
            this.sound(this.hog.mob, Compat.sound("entity.horse.saddle"), 1, 0.8F);
            this.sound(this.hog.mob, Compat.sound("entity.hoglin.angry"), 1.2F, 1);
            this.nowVisible();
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
