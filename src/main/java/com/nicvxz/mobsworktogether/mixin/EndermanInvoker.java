package com.nicvxz.mobsworktogether.mixin;

import net.minecraft.world.entity.monster.Enderman;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

@Mixin(Enderman.class)
public interface EndermanInvoker {
    @Invoker("teleport")
    boolean mwt$teleport(double x, double y, double z);
}
