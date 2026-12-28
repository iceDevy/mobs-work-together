package com.nicvxz.mobsworktogether.mixin;

import com.nicvxz.mobsworktogether.Platform;
import java.util.function.Consumer;
import net.minecraft.server.packs.repository.BuiltInPackSource;
import net.minecraft.server.packs.repository.Pack;
import net.minecraft.server.packs.repository.ServerPacksSource;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(BuiltInPackSource.class)
public abstract class BuiltInPackSourceMixin {
    @Inject(method = "loadPacks", at = @At("TAIL"))
    private void mwt$addPack(Consumer<Pack> result, CallbackInfo ci) {
        if ((Object) this instanceof ServerPacksSource) {
            Pack pack = Platform.dataPack();
            if (pack != null) {
                result.accept(pack);
            }
        }
    }
}
