package com.nicvxz.mobsworktogether.mixin;

import net.minecraft.world.entity.monster.Blaze;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

@Mixin(Blaze.class)
public interface BlazeInvoker {
    @Invoker("setCharged")
    void mwt$charged(boolean charged);
}
