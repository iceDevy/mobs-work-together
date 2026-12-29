package com.nicvxz.mobsworktogether.mixin;

import com.nicvxz.mobsworktogether.MobsWorkTogether;
import net.minecraft.server.MinecraftServer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(MinecraftServer.class)
public abstract class MinecraftServerMixin {
    @Inject(method = "runServer", at = @At("HEAD"))
    private void mwt$starting(CallbackInfo ci) {
        MobsWorkTogether.serverStarting();
        MobsWorkTogether.worldOpens((MinecraftServer) (Object) this);
    }

    @Inject(method = "stopServer", at = @At("HEAD"))
    private void mwt$stopping(CallbackInfo ci) {
        MobsWorkTogether.serverStopping();
    }
}
