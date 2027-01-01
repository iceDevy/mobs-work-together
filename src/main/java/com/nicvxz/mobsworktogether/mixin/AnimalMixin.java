package com.nicvxz.mobsworktogether.mixin;

import com.nicvxz.mobsworktogether.MobsWorkTogether;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Animal.class)
public abstract class AnimalMixin {
    @Inject(method = "setInLove", at = @At("TAIL"))
    private void mwt$fed(Player player, CallbackInfo ci) {
        if (player != null) {
            MobsWorkTogether.fed((Animal) (Object) this, player);
        }
    }
}
