package com.nicvxz.mobsworktogether.play;

import com.nicvxz.mobsworktogether.Compat;
import com.nicvxz.mobsworktogether.mixin.BlazeInvoker;
import com.nicvxz.mobsworktogether.team.Member;
import com.nicvxz.mobsworktogether.team.Role;
import com.nicvxz.mobsworktogether.team.Team;
import com.nicvxz.mobsworktogether.team.Voice;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.monster.Blaze;
import net.minecraft.world.phys.Vec3;

public final class SmokeScreen extends Play {
    private static final int SMOKE = 62;
    private final Member blaze;
    private final List<Member> runners;
    private final Vec3 way;
    private final Vec3 cloud;
    private int hits;
    private boolean out;

    private SmokeScreen(Team team, Member blaze, List<Member> runners) {
        super(PlayType.SMOKE_SCREEN, team);
        this.blaze = blaze;
        this.runners = runners;
        this.way = flatDirection(team.player.position(), runners.get(0).mob.position());
        this.cloud = team.player.position().add(this.way.scale(3.2));
        this.maxAge = 160;
        this.enlist(blaze);
        runners.forEach(this::enlist);
    }

    static Play plan(Team team) {
        ServerPlayer player = team.player;
        if (!team.isVisible()) {
            return null;
        }
        List<Member> blazes = team.free(m -> m.mob instanceof Blaze && m.distanceTo(player) > 4 && m.distanceTo(player) < 22 && m.sees(player));
        if (blazes.isEmpty()) {
            return null;
        }
        List<Member> runners = team.free(m -> m.role == Role.FRONT && Team.obeys(m.mob) && !m.mob.isBaby() && m.mob.onGround() && m.distanceTo(player) < 18
                && Math.abs(m.mob.getY() - player.getY()) < 3);
        return runners.isEmpty() ? null : new SmokeScreen(team, blazes.get(0), new ArrayList<>(runners.subList(0, Math.min(3, runners.size()))));
    }

    @Override
    protected void tick() {
        ServerPlayer player = this.player();
        if (this.age == 1) {
            Voice.call(this.blaze.mob);
            ((BlazeInvoker) this.blaze.mob).mwt$charged(true);
            this.sound(this.blaze.mob, Compat.sound("entity.blaze.shoot"), 1.4F, 0.5F);
            this.nowVisible();
        }
        if (this.age <= SMOKE) {
            this.blaze.lookAt(player);
            if (this.age % 3 == 0) {
                this.level.sendParticles(ParticleTypes.CAMPFIRE_COSY_SMOKE, this.cloud.x, this.cloud.y + 1, this.cloud.z, 9, 1.5, 0.7, 1.5, 0.004);
                this.level.sendParticles(ParticleTypes.LARGE_SMOKE, this.cloud.x, this.cloud.y + 1, this.cloud.z, 16, 1.6, 0.8, 1.6, 0.01);
            }
            for (int i = 0; i < this.runners.size() && !this.out; i++) {
                Member m = this.runners.get(i);
                double a = (i == 0 ? -1.75 : i == 1 ? 1.75 : Math.PI) + Math.atan2(this.way.z, this.way.x);
                m.walk(player.position().add(Math.cos(a) * 3, 0, Math.sin(a) * 3), 1.35, 1);
            }
            if (!this.out && this.age > 46) {
                this.out = true;
                this.runners.forEach(this::letGo);
            }
            return;
        }
        if (this.age == SMOKE + 1) {
            ((BlazeInvoker) this.blaze.mob).mwt$charged(false);
            this.letGo(this.blaze);
        }
        if (this.age > SMOKE + 50) {
            if (this.hits == 0) {
                this.beatenBy(player);
            }
            this.end();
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
        this.runners.remove(m);
        if (killer != null) {
            this.beatenBy(killer);
        }
        if (this.runners.isEmpty() || m == this.blaze) {
            this.end();
        }
    }

    @Override
    protected void cleanUp() {
        if (this.blaze.mob.isAlive()) {
            ((BlazeInvoker) this.blaze.mob).mwt$charged(false);
        }
    }
}
