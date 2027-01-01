package com.nicvxz.mobsworktogether.play;

import com.nicvxz.mobsworktogether.Compat;
import com.nicvxz.mobsworktogether.team.Member;
import com.nicvxz.mobsworktogether.team.Role;
import com.nicvxz.mobsworktogether.team.Team;
import com.nicvxz.mobsworktogether.team.Voice;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.monster.zombie.Zombie;
import net.minecraft.world.phys.Vec3;

public final class AnkleBreaker extends Play {
    private final Member actor;
    private final int side;
    private int step;
    private boolean bit;

    private AnkleBreaker(Team team, Member actor) {
        super(PlayType.ANKLE_BREAKER, team);
        this.actor = actor;
        this.side = team.level.getRandom().nextBoolean() ? 1 : -1;
        this.maxAge = 200;
        this.enlist(actor);
    }

    static Play plan(Team team) {
        if (!team.isVisible()) {
            return null;
        }
        for (Member m : team.free(m -> m.role == Role.FRONT && m.mob instanceof Zombie && Team.obeys(m.mob) && m.mob.onGround() && !m.mob.isInWater()
                && m.distanceTo(team.player) > 3.5 && m.distanceTo(team.player) < 10 && m.sees(team.player) && watches(team.player, m.mob.position(), 0.5))) {
            return new AnkleBreaker(team, m);
        }
        return null;
    }

    @Override
    protected void tick() {
        Mob mob = this.actor.mob;
        ServerPlayer player = this.player();
        this.actor.lookAt(player);
        Vec3 way = flatDirection(mob.position(), player.position());
        Vec3 left = new Vec3(-way.z * this.side, 0, way.x * this.side);
        if (this.step == 0) {
            if (this.actor.distanceTo(player) > 4.6) {
                this.actor.walk(player.position(), 1.35, 4.3);
                if (this.age > 80) {
                    this.end();
                }
                return;
            }
            if (!mob.onGround()) {
                return;
            }
            this.actor.stopWalking();
            this.nowVisible();
            Voice.call(mob);
            push(mob, left.scale(0.3).add(way.scale(0.08)).add(0, 0.2, 0));
        } else if (this.step == 8) {
            push(mob, left.scale(-0.3).add(way.scale(0.06)).add(0, 0.2, 0));
        } else if (this.step == 16) {
            push(mob, left.scale(0.34).add(0, 0.2, 0));
            Compat.swing(mob);
        } else if (this.step == 23) {
            Vec3 to = player.position().add(way.scale(2)).subtract(left.scale(1.1));
            if (Compat.isWalkable(mob, BlockPos.containing(to.x, to.y + 0.1, to.z))) {
                push(mob, toss(mob.position(), to, 11));
            }
        } else if (this.step == 35) {
            this.letGo(this.actor);
        } else if (this.step > 75) {
            this.end();
            return;
        }
        this.step++;
    }

    @Override
    public void playerHurt(DamageSource source, float amount) {
        this.bit |= source.getEntity() == this.actor.mob;
    }

    @Override
    public void hurt(Member m, DamageSource source, float amount) {
        ServerPlayer by = playerBehind(source);
        if (by != null && this.step > 0 && !this.bit && m.mob.isAlive()) {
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
