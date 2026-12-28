package com.nicvxz.mobsworktogether.play;

import com.nicvxz.mobsworktogether.Compat;
import com.nicvxz.mobsworktogether.team.Member;
import com.nicvxz.mobsworktogether.team.Role;
import com.nicvxz.mobsworktogether.team.Team;
import com.nicvxz.mobsworktogether.team.Voice;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.monster.Creeper;
import net.minecraft.world.entity.monster.spider.CaveSpider;
import net.minecraft.world.phys.Vec3;

public final class Airlift extends Play {
    private final Member spider;
    private final Member bomb;
    private boolean carrying;
    private boolean dropped;
    private int since;
    private double highest;
    private int stuck;

    private Airlift(Team team, Member spider, Member bomb) {
        super(PlayType.AIRLIFT, team);
        this.spider = spider;
        this.bomb = bomb;
        this.maxAge = 460;
        this.enlist(spider);
        this.enlist(bomb);
    }

    static Play plan(Team team) {
        if (team.unseenFor() > 160 || team.blockedFor() < 30 || flatSqr(team.targetPos(), team.player.position()) > 5 * 5) {
            return null;
        }
        int home = -1;
        for (Member s : team.free(m -> m.role == Role.SPIDER && !(m.mob instanceof CaveSpider) && Team.obeys(m.mob) && m.distanceTo(team.player) < 26)) {
            double up = team.player.getY() - s.mob.getY();
            if (up < 1.8 || up > 24) {
                continue;
            }
            Member best = null;
            for (Member b : team.free(m -> (m.mob instanceof Creeper || Role.isShoulders(m.mob)) && !Team.isLit(m.mob) && Team.obeys(m.mob) && m.mob.onGround()
                    && m.mob.distanceToSqr(s.mob) < 14 * 14)) {
                if (b.mob instanceof Creeper && home < 0) {
                    home = Homes.near(team.level, team.player.blockPosition()) ? 1 : 0;
                }
                if (b.mob instanceof Creeper ? home == 0 && (best == null || !(best.mob instanceof Creeper)) : best == null) {
                    best = b;
                }
            }
            if (best != null) {
                return new Airlift(team, s, best);
            }
        }
        return null;
    }

    @Override
    protected void tick() {
        Mob s = this.spider.mob;
        Mob c = this.bomb.mob;
        ServerPlayer player = this.player();
        this.since++;
        if (this.dropped) {
            if (!(c instanceof Creeper creeper)) {
                this.end();
            } else if (this.since > 70 || this.bomb.distanceTo(player) > 8) {
                creeper.setSwellDir(-1);
                this.end();
            } else if (this.bomb.distanceTo(player) < 4.2) {
                this.bomb.stopWalking();
                creeper.setSwellDir(1);
            } else {
                this.bomb.walk(player.position(), 1.2, 1.5);
            }
            return;
        }
        if (!this.carrying) {
            if (this.since > 100) {
                this.end();
                return;
            }
            this.spider.walk(c.position(), 1.15, 1.2);
            this.bomb.walk(s.position(), 1.1, 1.3);
            if (s.distanceToSqr(c) < 2.2 * 2.2) {
                this.bomb.stopWalking();
                this.spider.stopWalking();
                this.mount(c, s);
                this.carrying = c.isPassenger();
                this.since = 0;
                this.highest = s.getY();
                Voice.call(s);
                this.sound(s, Compat.sound("entity.horse.saddle"), 0.9F, 0.8F);
                this.nowVisible();
            }
            return;
        }
        if (!c.isPassenger() || c instanceof Creeper && this.since % 15 == 14 && Homes.near(this.level, player.blockPosition())) {
            this.end();
            return;
        }
        double away = flat(s, player);
        if (this.since % 5 == 1) {
            s.getNavigation().moveTo(player.getX(), player.getY(), player.getZ(), 1.15);
        }
        if (away < 5 && s.getY() < player.getY() + 0.2) {
            s.getMoveControl().setWantedPosition(player.getX(), player.getY(), player.getZ(), 1.15);
        }
        if (s.getY() > this.highest + 0.4) {
            this.highest = s.getY();
            this.stuck = 0;
        } else if (++this.stuck > 130) {
            this.end();
            return;
        }
        if (s.getY() > player.getY() - 0.7 && away < 2.6 || away < 1.8 && Math.abs(s.getY() - player.getY()) < 1.4) {
            this.dropped = true;
            this.since = 0;
            dismount(c);
            Vec3 in = flatDirection(c.position(), player.position());
            push(c, new Vec3(in.x * 0.18, 0.2, in.z * 0.18));
            Voice.call(s);
            this.release(this.spider);
        }
    }

    @Override
    public void hurt(Member m, DamageSource source, float amount) {
        ServerPlayer by = playerBehind(source);
        if (by != null && this.carrying && !this.dropped) {
            this.letGo(by);
        }
    }

    private void letGo(ServerPlayer by) {
        Mob c = this.bomb.mob;
        dismount(c);
        if (c.isAlive()) {
            double a = this.random().nextDouble() * Math.PI * 2;
            push(c, new Vec3(Math.cos(a) * 0.15, 0.1, Math.sin(a) * 0.15));
        }
        this.beatenBy(by);
        this.end();
    }

    @Override
    protected void lost(Member m, ServerPlayer killer) {
        if (m == this.spider && this.dropped) {
            return;
        }
        if (killer != null && this.carrying) {
            this.letGo(killer);
        } else {
            this.end();
        }
    }

    @Override
    protected void cleanUp() {
        dismount(this.bomb.mob);
    }
}
