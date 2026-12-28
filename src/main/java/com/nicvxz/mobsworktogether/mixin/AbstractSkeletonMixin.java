package com.nicvxz.mobsworktogether.mixin;

import com.nicvxz.mobsworktogether.team.Formation;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.monster.skeleton.AbstractSkeleton;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(AbstractSkeleton.class)
public abstract class AbstractSkeletonMixin {
    @Inject(method = "performRangedAttack", at = @At("HEAD"), cancellable = true)
    private void mwt$holdFire(LivingEntity target, float power, CallbackInfo ci) {
        if (Formation.holdsFire((AbstractSkeleton) (Object) this, target)) {
            ci.cancel();
        }
    }
}
