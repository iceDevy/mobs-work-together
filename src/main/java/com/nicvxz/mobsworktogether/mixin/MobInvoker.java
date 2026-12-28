package com.nicvxz.mobsworktogether.mixin;

import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.goal.GoalSelector;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;
import org.spongepowered.asm.mixin.gen.Invoker;

@Mixin(Mob.class)
public interface MobInvoker {
    @Invoker("getAmbientSound")
    SoundEvent mwt$ambientSound();

    @Accessor("goalSelector")
    GoalSelector mwt$goals();
}
