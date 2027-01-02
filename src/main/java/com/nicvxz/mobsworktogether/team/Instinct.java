package com.nicvxz.mobsworktogether.team;

import com.nicvxz.mobsworktogether.Compat;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.monster.hoglin.HoglinBase;

public final class Instinct {
    private Instinct() {}

    public static boolean has(Mob mob) {
        return !Compat.hasNoBrain(mob);
    }

    public static LivingEntity target(Mob mob) {
        LivingEntity target = mob.getTarget();
        if (target == null && mob instanceof HoglinBase && mob.getBrain().hasMemoryValue(MemoryModuleType.ATTACK_TARGET)) {
            return mob.getBrain().getMemory(MemoryModuleType.ATTACK_TARGET).orElse(null);
        }
        return target;
    }

    public static void pause(Mob mob, int ticks) {
        if (has(mob)) {
            ((TeamMob) mob).mobsworktogether$busyUntil(mob.level().getGameTime() + ticks);
        }
    }

    public static void resume(Mob mob) {
        if (has(mob)) {
            ((TeamMob) mob).mobsworktogether$busyUntil(0);
        }
    }

    public static void hunt(Mob mob, ServerPlayer player) {
        if (has(mob)) {
            mob.getBrain().setMemory(MemoryModuleType.ANGRY_AT, player.getUUID());
            mob.getBrain().setMemory(MemoryModuleType.ATTACK_TARGET, player);
        } else {
            mob.setTarget(player);
        }
    }
}
