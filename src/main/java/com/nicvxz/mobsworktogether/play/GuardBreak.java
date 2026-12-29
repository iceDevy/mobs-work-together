package com.nicvxz.mobsworktogether.play;

import com.nicvxz.mobsworktogether.Compat;
import com.nicvxz.mobsworktogether.team.Member;
import com.nicvxz.mobsworktogether.team.Role;
import com.nicvxz.mobsworktogether.team.Team;
import com.nicvxz.mobsworktogether.team.Voice;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.monster.illager.Vindicator;
import net.minecraft.world.entity.monster.zombie.Zombie;
import net.minecraft.world.phys.Vec3;

public final class GuardBreak extends Play {
    private final Member heavy;
    private int windUp;
    private int charge;
    private boolean landed;

    private GuardBreak(Team team, Member heavy) {
        super(PlayType.GUARD_BREAK, team);
        this.heavy = heavy;
        this.maxAge = 140;
        this.enlist(heavy);
    }

    static Play plan(Team team) {
        ServerPlayer player = team.player;
        if (!player.isBlocking() || !team.isVisible()) {
            return null;
        }
        for (Member m : team.free(m -> m.role == Role.FRONT && (m.mob instanceof Zombie && !m.mob.isBaby() || m.mob instanceof Vindicator) && Team.obeys(m.mob)
                && m.mob.onGround() && m.distanceTo(player) > 2 && m.distanceTo(player) < 10 && m.sees(player))) {
            return new GuardBreak(team, m);
        }
        return null;
    }

    @Override
    protected void tick() {
        Mob mob = this.heavy.mob;
        ServerPlayer player = this.player();
        this.heavy.lookAt(player);
        if (this.charge > 0) {
            if (!this.landed && touches(mob, player)) {
                this.landed = true;
                Vec3 way = flatDirection(mob.position(), player.position());
                if (player.isBlocking()) {
                    Compat.lowerShield(player, 50);
                    this.level.playSound(null, player, Compat.sound("item.shield.break"), player.getSoundSource(), 1, 0.9F);
                    push(player, new Vec3(way.x * 0.45, 0.2, way.z * 0.45));
                    this.team.rush(50);
                }
                Compat.swing(mob);
                this.end();
            } else if (++this.charge > 16) {
                mob.addEffect(Compat.slowness(50, 3));
                this.heavy.restFromPlays(100);
                this.beatenBy(player);
                this.end();
            }
            return;
        }
        if (this.windUp == 0) {
            if (this.heavy.distanceTo(player) > 4.2) {
                this.heavy.walk(player.position(), 1.2, 4);
                if (this.age > 60) {
                    this.end();
                }
                return;
            }
            Voice.call(mob);
            this.nowVisible();
        }
        this.heavy.stopWalking();
        if (this.windUp % 5 == 0) {
            this.level.sendParticles(ParticleTypes.CRIT, mob.getX(), mob.getY(0.8), mob.getZ(), 6, 0.3, 0.3, 0.3, 0.1);
        }
        if (++this.windUp >= 20) {
            this.charge = 1;
            Vec3 way = flatDirection(mob.position(), player.position());
            push(mob, new Vec3(way.x * 0.95, 0.24, way.z * 0.95));
            this.sound(mob, Compat.sound("entity.zombie.attack_iron_door"), 0.7F, 0.7F);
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
