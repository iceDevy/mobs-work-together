package com.nicvxz.mobsworktogether.mixin;

import com.nicvxz.mobsworktogether.team.Fuse;
import net.minecraft.world.entity.ai.goal.SwellGoal;
import net.minecraft.world.entity.monster.Creeper;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(SwellGoal.class)
public abstract class SwellGoalMixin {
    @Shadow
    @Final
    private Creeper creeper;

    @Inject(method = "canUse", at = @At("HEAD"), cancellable = true)
    private void mwt$oneByOne(CallbackInfoReturnable<Boolean> cir) {
        if (Fuse.mustWait(this.creeper)) {
            this.creeper.setSwellDir(-1);
            cir.setReturnValue(false);
        }
    }
}
