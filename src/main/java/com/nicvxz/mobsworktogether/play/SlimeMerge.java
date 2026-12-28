package com.nicvxz.mobsworktogether.play;

import com.nicvxz.mobsworktogether.team.Member;
import com.nicvxz.mobsworktogether.team.Team;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.monster.cubemob.AbstractCubeMob;
import net.minecraft.world.entity.monster.cubemob.MagmaCube;
import net.minecraft.world.entity.monster.cubemob.Slime;
import net.minecraft.world.phys.Vec3;

public final class SlimeMerge extends Play {
    private final List<Member> parts;
    private final Vec3 middle;
    private int nextHop;

    private SlimeMerge(Team team, List<Member> parts) {
        super(PlayType.SLIME_MERGE, team);
        this.parts = parts;
        this.maxAge = 130;
        Vec3 sum = Vec3.ZERO;
        for (Member m : parts) {
            sum = sum.add(m.mob.position());
            this.enlist(m);
        }
        this.middle = sum.scale(1.0 / parts.size());
    }

    static Play plan(Team team) {
        List<Member> cubes = team.free(m -> (m.mob instanceof Slime || m.mob instanceof MagmaCube) && !m.mob.isBaby() && ((AbstractCubeMob) m.mob).getSize() <= 2
                && m.distanceTo(team.player) > 3 && m.distanceTo(team.player) < 24);
        for (Member first : cubes) {
            List<Member> same = new ArrayList<>();
            for (Member m : cubes) {
                if (m.mob.getType() == first.mob.getType() && size(m) == size(first) && m.mob.distanceToSqr(first.mob) < 7 * 7
                        && Math.abs(m.mob.getY() - first.mob.getY()) < 2) {
                    same.add(m);
                }
            }
            if (same.size() >= 3) {
                return new SlimeMerge(team, new ArrayList<>(same.subList(0, 3)));
            }
        }
        return null;
    }

    private static int size(Member m) {
        return ((AbstractCubeMob) m.mob).getSize();
    }

    @Override
    protected void tick() {
        if (this.age == 1) {
            this.nowVisible();
        }
        boolean hop = --this.nextHop <= 0;
        if (hop) {
            this.nextHop = 13;
        }
        boolean together = true;
        for (Member m : this.parts) {
            Mob mob = m.mob;
            double left = Math.sqrt(flatSqr(mob.position(), this.middle));
            together &= left < 0.55 * size(m) + 0.35;
            Vec3 way = flatDirection(mob.position(), this.middle);
            mob.setYRot((float) Math.toDegrees(Math.atan2(way.z, way.x)) - 90);
            if (hop && mob.onGround() && left > 0.3) {
                double v = Math.min(0.42, left * 0.12);
                push(mob, new Vec3(way.x * v, 0.4, way.z * v));
                this.sound(mob, size(m) > 1 ? SoundEvents.SLIME_JUMP : SoundEvents.SLIME_JUMP_SMALL, 0.8F, 1.2F);
            }
        }
        if (together && this.age > 34) {
            AbstractCubeMob big = (AbstractCubeMob) this.parts.get(0).mob;
            int size = big.getSize();
            for (int i = 1; i < this.parts.size(); i++) {
                Mob gone = this.parts.get(i).mob;
                this.release(this.parts.get(i));
                gone.discard();
            }
            big.setPos(this.middle.x, big.getY() + 0.05, this.middle.z);
            big.setSize(size * 2, true);
            big.setTarget(this.player());
            this.level.sendParticles(big instanceof MagmaCube ? ParticleTypes.FLAME : ParticleTypes.ITEM_SLIME, this.middle.x, big.getY() + size * 0.5, this.middle.z,
                    40, size * 0.5, size * 0.4, size * 0.5, 0.1);
            this.sound(big, SoundEvents.SLIME_SQUISH, 1.5F, 0.6F);
            this.end();
        }
    }

    @Override
    public void hurt(Member m, DamageSource source, float amount) {
        ServerPlayer by = playerBehind(source);
        if (by != null) {
            this.fallApart(by);
        }
    }

    private void fallApart(ServerPlayer by) {
        for (Member p : this.parts) {
            Vec3 out = flatDirection(this.middle, p.mob.position());
            push(p.mob, new Vec3(out.x * 0.35, 0.35, out.z * 0.35));
        }
        this.beatenBy(by);
        this.end();
    }

    @Override
    protected void lost(Member m, ServerPlayer killer) {
        this.parts.remove(m);
        if (killer != null) {
            this.fallApart(killer);
        } else {
            this.end();
        }
    }
}
