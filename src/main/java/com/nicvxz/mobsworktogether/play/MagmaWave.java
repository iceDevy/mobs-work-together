package com.nicvxz.mobsworktogether.play;

import com.nicvxz.mobsworktogether.Compat;
import com.nicvxz.mobsworktogether.team.Member;
import com.nicvxz.mobsworktogether.team.Team;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.monster.cubemob.MagmaCube;
import net.minecraft.world.phys.Vec3;

public final class MagmaWave extends Play {
    private static final int BEAT = 17;
    private static final int WARNING = 11;
    private final List<Member> cubes;
    private int at;
    private int clock = -14;
    private int hits;

    private MagmaWave(Team team, List<Member> cubes) {
        super(PlayType.MAGMA_WAVE, team);
        this.cubes = cubes;
        this.maxAge = 240;
        cubes.forEach(this::enlist);
    }

    static Play plan(Team team) {
        if (!team.isVisible()) {
            return null;
        }
        List<Member> cubes = team.free(m -> m.mob instanceof MagmaCube c && c.getSize() >= 2 && m.mob.getTarget() == team.player && m.distanceTo(team.player) > 2.5 && m.distanceTo(team.player) < 12
                && Math.abs(m.mob.getY() - team.player.getY()) < 4 && m.sees(team.player));
        return cubes.size() < 2 ? null : new MagmaWave(team, new ArrayList<>(cubes.subList(0, Math.min(4, cubes.size()))));
    }

    @Override
    protected void tick() {
        ServerPlayer player = this.player();
        for (Member m : this.cubes) {
            Vec3 way = flatDirection(m.mob.position(), player.position());
            m.mob.setYRot((float) Math.toDegrees(Math.atan2(way.z, way.x)) - 90);
        }
        if (this.age == 1) {
            this.nowVisible();
            this.cubes.forEach(m -> this.sound(m.mob, Compat.sound("entity.magma_cube.squish"), 1.3F, 0.6F));
        }
        this.clock++;
        if (this.at >= this.cubes.size()) {
            if (this.clock > 30) {
                if (this.hits == 0) {
                    this.beatenBy(player);
                }
                this.end();
            }
            return;
        }
        if (this.clock < 0) {
            return;
        }
        Mob mob = this.cubes.get(this.at).mob;
        if (this.clock < WARNING) {
            if (this.clock % 2 == 0) {
                this.level.sendParticles(ParticleTypes.FLAME, mob.getX(), mob.getY() + 0.1, mob.getZ(), 5, mob.getBbWidth() * 0.5, 0.05, mob.getBbWidth() * 0.5, 0.02);
            }
        } else if (mob.onGround() || this.clock > WARNING + 12) {
            if (mob.onGround()) {
                Vec3 to = this.ahead(6);
                double far = Math.sqrt(flatSqr(mob.position(), to));
                Vec3 end = far > 13 ? mob.position().add(flatDirection(mob.position(), to).scale(13)) : to;
                push(mob, toss(mob.position(), new Vec3(end.x, player.getY(), end.z), 15));
                this.sound(mob, Compat.sound("entity.magma_cube.jump"), 1.4F, 0.8F);
            }
            this.at++;
            this.clock = this.at >= this.cubes.size() ? 0 : WARNING - BEAT;
        }
    }

    @Override
    public void playerHurt(DamageSource source, float amount) {
        Member m = Member.of(source.getEntity());
        if (m != null && m.play == this) {
            this.hits++;
        }
    }

    @Override
    protected void lost(Member m, ServerPlayer killer) {
        int i = this.cubes.indexOf(m);
        this.cubes.remove(m);
        if (i >= 0 && i < this.at) {
            this.at--;
        }
        if (killer != null) {
            this.beatenBy(killer);
        }
        if (this.cubes.isEmpty()) {
            this.end();
        }
    }
}
