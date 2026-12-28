package com.nicvxz.mobsworktogether.mixin;

import com.nicvxz.mobsworktogether.team.TeamMob;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.Brain;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Brain.class)
public abstract class BrainMixin {
    @Inject(method = "tick", at = @At("HEAD"), cancellable = true)
    private void mwt$pause(ServerLevel level, LivingEntity body, CallbackInfo ci) {
        if (body instanceof TeamMob mob && mob.mobsworktogether$busyUntil() > level.getGameTime()) {
            ci.cancel();
        }
    }
}
