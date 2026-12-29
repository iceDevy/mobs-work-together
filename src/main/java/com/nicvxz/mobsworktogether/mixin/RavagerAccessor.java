package com.nicvxz.mobsworktogether.mixin;

import net.minecraft.world.entity.monster.Ravager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(Ravager.class)
public interface RavagerAccessor {
    @Accessor("stunnedTick")
    void mwt$stun(int ticks);
}
