package com.nicvxz.mobsworktogether.play;

import com.nicvxz.mobsworktogether.Compat;
import com.nicvxz.mobsworktogether.team.Member;
import com.nicvxz.mobsworktogether.team.Role;
import com.nicvxz.mobsworktogether.team.Team;
import com.nicvxz.mobsworktogether.team.Voice;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.monster.Witch;
import net.minecraft.world.item.ItemStack;

public final class WitchDoctor extends Play {
    private final Member witch;
    private final Member patient;
    private int aim;
    private boolean thrown;
    private int after;
    private float before;

    private WitchDoctor(Team team, Member witch, Member patient) {
        super(PlayType.WITCH_DOCTOR, team);
        this.witch = witch;
        this.patient = patient;
        this.maxAge = 140;
        this.enlist(witch);
        this.enlist(patient);
    }

    static Play plan(Team team) {
        for (Member w : team.free(m -> m.role == Role.HEALER && m.mob instanceof Witch witch && !witch.isDrinkingPotion())) {
            Member worst = null;
            for (Member m : team.free(m -> m != w && m.role != Role.HEALER && Team.obeys(m.mob) && !Team.isLit(m.mob) && m.mob.getHealth() < m.mob.getMaxHealth() * 0.55F
                    && m.mob.distanceToSqr(w.mob) < 15 * 15 && w.sees(m.mob))) {
                if (worst == null || m.mob.getHealth() < worst.mob.getHealth()) {
                    worst = m;
                }
            }
            if (worst != null) {
                return new WitchDoctor(team, w, worst);
            }
        }
        return null;
    }

    @Override
    protected void tick() {
        Mob w = this.witch.mob;
        Mob p = this.patient.mob;
        if (this.thrown) {
            if (p.getHealth() > this.before) {
                this.level.sendParticles(ParticleTypes.HEART, p.getX(), p.getY(1.1), p.getZ(), 5, 0.4, 0.3, 0.4, 0);
                this.end();
            } else if (++this.after > 30) {
                this.end();
            }
            return;
        }
        if (this.age == 1) {
            Voice.call(p);
            this.nowVisible();
        }
        double distance = Math.sqrt(p.distanceToSqr(w));
        boolean tooClose = this.patient.distanceTo(this.player()) < 5;
        if (distance > 6 || tooClose) {
            this.patient.walk(w.position().add(flatDirection(this.player().position(), w.position()).scale(1.5)), 1.3, 1.5);
        } else {
            this.patient.stopWalking();
        }
        this.witch.stopWalking();
        this.witch.lookAt(p);
        if (distance < 9 && (!tooClose || this.age > 70) && this.witch.sees(p)) {
            if (++this.aim == 1) {
                this.sound(w, SoundEvents.WITCH_CELEBRATE, 1, 1.1F);
            }
        }
        if (this.aim > 14) {
            this.thrown = true;
            this.before = p.getHealth();
            ItemStack potion = Compat.potion(p.isInvertedHealAndHarm());
            double dx = p.getX() - w.getX();
            double dz = p.getZ() - w.getZ();
            double far = Math.sqrt(dx * dx + dz * dz);
            Compat.throwPotion(this.level, w, potion, dx, p.getEyeY() - 1.1 - w.getY() + far * 0.2, dz,
                    far <= 2 ? 0.45F : 0.75F, 1);
            this.sound(w, SoundEvents.WITCH_THROW, 1, 0.9F);
            Compat.swing(w);
        } else if (this.age > 110) {
            this.end();
        }
    }

    @Override
    protected void lost(Member m, ServerPlayer killer) {
        if (killer != null && !(this.thrown && m == this.witch)) {
            this.beatenBy(killer);
        }
        this.end();
    }
}
