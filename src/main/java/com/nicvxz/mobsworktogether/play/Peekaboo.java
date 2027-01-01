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
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

public final class Peekaboo extends Play {
    private final Member actor;
    private final Vec3 spot;
    private int waiting;
    private int out;

    private Peekaboo(Team team, Member actor, Vec3 spot) {
        super(PlayType.PEEKABOO, team);
        this.actor = actor;
        this.spot = spot;
        this.maxAge = 460;
        this.enlist(actor);
    }

    static Play plan(Team team) {
        for (Member m : team.free(m -> m.role == Role.FRONT && m.mob instanceof Zombie && Team.obeys(m.mob) && m.mob.onGround() && m.distanceTo(team.player) < 14)) {
            Vec3 spot = hidingPlace(team, m.mob);
            return spot == null ? null : new Peekaboo(team, m, spot);
        }
        return null;
    }

    public static Vec3 hidingPlace(Team team, Mob mob) {
        ServerPlayer player = team.player;
        double from = team.level.getRandom().nextDouble() * Math.PI * 2;
        for (int i = 0; i < 20; i++) {
            double a = from + i * 2.4;
            double r = 4 + i % 5;
            BlockPos at = BlockPos.containing(player.getX() + Math.cos(a) * r, player.getY() + 0.1, player.getZ() + Math.sin(a) * r);
            if (!Compat.isWalkable(mob, at) || !team.level.getBlockState(at).getCollisionShape(team.level, at).isEmpty()
                    || !team.level.getBlockState(at.above()).getCollisionShape(team.level, at.above()).isEmpty()) {
                continue;
            }
            Vec3 feet = new Vec3(at.getX() + 0.5, at.getY(), at.getZ() + 0.5);
            if (isHidden(team, player, feet.add(0, 0.3, 0)) && isHidden(team, player, feet.add(0, 1.7, 0))) {
                return feet;
            }
        }
        return null;
    }

    private static boolean isHidden(Team team, ServerPlayer player, Vec3 at) {
        return team.level.clip(new ClipContext(player.getEyePosition(), at, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, player)).getType() != HitResult.Type.MISS;
    }

    @Override
    protected void tick() {
        Mob mob = this.actor.mob;
        ServerPlayer player = this.player();
        if (this.out > 0) {
            if (++this.out > 60) {
                this.end();
            }
            return;
        }
        if (this.waiting == 0) {
            if (this.actor.walk(this.spot, 1.35, 0.6)) {
                this.waiting = 1;
            } else if (this.age > 120 || this.actor.failedPaths() > 2) {
                this.end();
            }
            return;
        }
        this.waiting++;
        mob.setAggressive(false);
        mob.ambientSoundTime = -100;
        this.actor.lookAt(player);
        double distance = this.actor.distanceTo(player);
        boolean seen = this.actor.sees(player);
        if (distance < 3.2 || seen && distance < 4.5) {
            this.out = 1;
            this.nowVisible();
            Voice.call(mob);
            Vec3 way = flatDirection(mob.position(), player.position());
            push(mob, new Vec3(way.x * 0.45, 0.28, way.z * 0.45));
            this.letGo(this.actor);
        } else if (seen && this.waiting > 10 && watches(player, mob.position(), 0.8)) {
            this.beatenBy(player);
            this.end();
        } else if (this.waiting > 260) {
            this.end();
        }
    }

    @Override
    public void hurt(Member m, DamageSource source, float amount) {
        ServerPlayer by = playerBehind(source);
        if (by != null && this.waiting > 0 && this.out == 0 && m.mob.isAlive()) {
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
