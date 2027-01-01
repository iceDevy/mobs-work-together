package com.nicvxz.mobsworktogether.play;

import com.nicvxz.mobsworktogether.Compat;
import com.nicvxz.mobsworktogether.team.Member;
import com.nicvxz.mobsworktogether.team.Team;
import com.nicvxz.mobsworktogether.team.Voice;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.monster.Creeper;
import net.minecraft.world.entity.monster.skeleton.AbstractSkeleton;
import net.minecraft.world.entity.monster.spider.Spider;
import net.minecraft.world.entity.monster.zombie.Zombie;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.Vec3;

public final class PlayDead extends Play {
    private final Member actor;
    private final float yaw;
    private ItemEntity bait;
    private int lying;
    private int rising;
    private boolean fallen;
    private boolean grabs;

    private PlayDead(Team team, Member actor) {
        super(PlayType.PLAY_DEAD, team);
        this.actor = actor;
        this.yaw = actor.mob.yBodyRot;
        this.maxAge = 520;
        this.enlist(actor);
    }

    static Play plan(Team team) {
        if (!team.isVisible()) {
            return null;
        }
        for (Member m : team.free(PlayDead::canFake)) {
            return new PlayDead(team, m);
        }
        return null;
    }

    public static Play of(Member m) {
        return m.isFree() && canFake(m) ? new PlayDead(m.team, m) : null;
    }

    private static boolean canFake(Member m) {
        Mob mob = m.mob;
        return (mob instanceof Zombie && !mob.isBaby() || mob instanceof AbstractSkeleton || mob instanceof Spider || mob instanceof Creeper) && Team.obeys(mob)
                && !Team.isLit(mob) && !mob.isInWater() && !mob.isOnFire() && mob.getHealth() < mob.getMaxHealth() * 0.5F && m.distanceTo(m.team.player) < 14;
    }

    @Override
    protected void tick() {
        Mob mob = this.actor.mob;
        ServerPlayer player = this.player();
        if (this.rising > 0) {
            this.rise(mob, player);
            return;
        }
        this.actor.stopWalking();
        mob.setAggressive(false);
        mob.ambientSoundTime = -100;
        if (++this.lying == 2) {
            this.fallen = true;
            this.level.broadcastEntityEvent(mob, (byte) 3);
        } else if (this.lying == 4 && Compat.mobsDropLoot(this.level)) {
            this.bait = new ItemEntity(this.level, mob.getX(), mob.getY() + 0.5, mob.getZ(), new ItemStack(loot(mob)));
            this.bait.setNeverPickUp();
            this.level.addFreshEntity(this.bait);
        } else if (this.lying > 30 && this.lying % 40 == 0 && mob.getHealth() < mob.getMaxHealth() * 0.5F) {
            mob.heal(1);
        }
        if (mob.isOnFire() || mob.isInWater()) {
            this.end();
            return;
        }
        if (this.lying < 30) {
            return;
        }
        double distance = this.actor.distanceTo(player);
        this.grabs = distance < 1.9 && !(mob instanceof Spider) && !(mob instanceof Creeper);
        if (distance < 1.9 || distance < 8 && this.lying > 45 && !watches(player, mob.position(), 0.1) || this.lying > 260) {
            this.rising = 1;
        }
    }

    private void rise(Mob mob, ServerPlayer player) {
        if (this.rising < 9) {
            this.actor.stopWalking();
        }
        if (this.rising == 1) {
            this.nowVisible();
            turn(mob, (mob instanceof Spider ? 90 : 180) - this.yaw);
            mob.setPose(Pose.SLEEPING);
            this.standUp();
            Voice.call(mob);
            if (this.grabs) {
                player.addEffect(Compat.slowness(45, 3));
                this.sound(player, Compat.sound("item.armor.equip_leather"), 1, 0.6F);
            }
        } else if (this.rising == 9) {
            mob.setPose(Pose.STANDING);
            this.level.sendParticles(ParticleTypes.WHITE_ASH, mob.getX(), mob.getY() + 0.8, mob.getZ(), 10, 0.3, 0.5, 0.3, 0);
            Vec3 way = flatDirection(mob.position(), player.position());
            turn(mob, (float) Math.toDegrees(Math.atan2(way.z, way.x)) - 90);
            if (mob instanceof Zombie && this.actor.distanceTo(player) < 6 && mob.onGround()) {
                push(mob, new Vec3(way.x * 0.42, 0.32, way.z * 0.42));
            }
            this.removeBait();
            Compat.swing(mob);
            this.letGo(this.actor);
        } else if (this.rising > 70) {
            this.end();
            return;
        }
        this.rising++;
    }

    private static void turn(Mob mob, float yaw) {
        mob.setYRot(yaw);
        mob.setYHeadRot(yaw);
        mob.setYBodyRot(yaw);
    }

    private void standUp() {
        if (this.fallen) {
            this.fallen = false;
            Compat.showAgain(this.level, this.actor.mob);
        }
    }

    private void removeBait() {
        if (this.bait != null) {
            this.bait.discard();
            this.bait = null;
        }
    }

    private static Item loot(Mob mob) {
        return mob instanceof Zombie ? Items.ROTTEN_FLESH : mob instanceof AbstractSkeleton ? Items.BONE : mob instanceof Spider ? Items.STRING : Items.GUNPOWDER;
    }

    @Override
    public void hurt(Member m, DamageSource source, float amount) {
        if (this.rising >= 9 || !m.mob.isAlive() || this.lying < 2) {
            return;
        }
        ServerPlayer by = playerBehind(source);
        if (by != null) {
            this.beatenBy(by);
        }
        this.end();
    }

    @Override
    protected void lost(Member m, ServerPlayer killer) {
        if (killer != null) {
            this.beatenBy(killer);
        }
        this.end();
    }

    @Override
    protected void cleanUp() {
        this.removeBait();
        if (this.actor.mob.isAlive()) {
            if (this.actor.mob.getPose() == Pose.SLEEPING) {
                this.actor.mob.setPose(Pose.STANDING);
            }
            this.standUp();
        }
    }
}
