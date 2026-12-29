package com.nicvxz.mobsworktogether.play;

import com.nicvxz.mobsworktogether.Compat;
import com.nicvxz.mobsworktogether.Config;
import com.nicvxz.mobsworktogether.team.Habits;
import com.nicvxz.mobsworktogether.team.Playbook;
import com.nicvxz.mobsworktogether.team.Role;
import com.nicvxz.mobsworktogether.team.Team;
import com.nicvxz.mobsworktogether.team.Voice;
import java.util.UUID;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.monster.skeleton.AbstractSkeleton;
import net.minecraft.world.entity.monster.zombie.Zombie;
import net.minecraft.world.entity.raid.Raider;

public final class Grudge {
    private Grudge() {}

    public static void won(ServerPlayer player, DamageSource source) {
        if (!Config.on(PlayType.GRUDGE) || !(source.getEntity() instanceof Mob mob) || !mob.isAlive() || mob instanceof Raider
                || !(mob instanceof Zombie || mob instanceof AbstractSkeleton) || !Team.obeys(mob) || Role.of(mob) == null || Show.isCast(mob)
                || !mob.getItemBySlot(EquipmentSlot.HEAD).isEmpty()) {
            return;
        }
        ServerLevel level = Compat.level(player);
        UUID old = Habits.rival(player);
        if (old != null && level.getEntity(old) instanceof Mob before && before.isAlive()) {
            return;
        }
        take(player, mob);
    }

    static void take(ServerPlayer player, Mob mob) {
        mob.setItemSlot(EquipmentSlot.HEAD, Compat.head(player));
        mob.setDropChance(EquipmentSlot.HEAD, 2);
        mob.setPersistenceRequired();
        Habits.rival(player, mob.getUUID());
    }

    public static void look(ServerPlayer player) {
        UUID id = Habits.rival(player);
        if (id == null || !Config.on(PlayType.GRUDGE)) {
            return;
        }
        Entity e = Compat.level(player).getEntity(id);
        if (!(e instanceof Mob mob) || !mob.isAlive()) {
            return;
        }
        if (mob.getTarget() == null && mob.distanceToSqr(player) < 40 * 40 && mob.canAttack(player) && mob.getSensing().hasLineOfSight(player)) {
            mob.setTarget(player);
            Voice.call(mob);
        }
        if (mob.getTarget() == player && mob.distanceToSqr(player) < 24 * 24) {
            Playbook.seen(player, PlayType.GRUDGE);
        }
    }

    public static void died(Mob mob, DamageSource source) {
        if (!(mob.level() instanceof ServerLevel level)) {
            return;
        }
        for (ServerPlayer player : level.getServer().getPlayerList().getPlayers()) {
            if (mob.getUUID().equals(Habits.rival(player))) {
                Habits.rival(player, null);
                if (source.getEntity() == player) {
                    Playbook.beaten(player, PlayType.GRUDGE);
                }
            }
        }
    }
}
