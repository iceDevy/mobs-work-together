package com.nicvxz.mobsworktogether.mixin;

import com.nicvxz.mobsworktogether.MobsWorkTogether;
import java.util.function.BooleanSupplier;
import net.minecraft.core.Holder;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.gameevent.GameEvent;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ServerLevel.class)
public abstract class ServerLevelMixin {
    @Inject(method = "tick", at = @At("TAIL"))
    private void mwt$tick(BooleanSupplier haveTime, CallbackInfo ci) {
        MobsWorkTogether.levelTick((ServerLevel) (Object) this);
    }

    @Inject(method = "gameEvent", at = @At("HEAD"))
    //#if MC >= 12101
    private void mwt$noise(Holder<GameEvent> event, Vec3 position, GameEvent.Context context, CallbackInfo ci) {
    //#else
    //$$ private void mwt$noise(GameEvent event, Vec3 position, GameEvent.Context context, CallbackInfo ci) {
    //#endif
        MobsWorkTogether.noise((ServerLevel) (Object) this, event, position, context.sourceEntity(), context.affectedState());
    }
}
