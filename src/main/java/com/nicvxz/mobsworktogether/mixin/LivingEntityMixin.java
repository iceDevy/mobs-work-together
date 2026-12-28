package com.nicvxz.mobsworktogether.mixin;

import com.nicvxz.mobsworktogether.MobsWorkTogether;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(LivingEntity.class)
public abstract class LivingEntityMixin {
    @Shadow
    protected boolean dead;

    //#if MC >= 12111
    @Inject(method = "hurtServer", at = @At("RETURN"))
    private void mwt$hurt(ServerLevel level, DamageSource source, float damage, CallbackInfoReturnable<Boolean> cir) {
        if (cir.getReturnValueZ()) {
            MobsWorkTogether.hurt((LivingEntity) (Object) this, source, damage);
        }
    }

    @Inject(method = "applyItemBlocking", at = @At("RETURN"))
    //#if MC >= 260400
    //$$ private void mwt$blocked(ServerLevel level, DamageSource source, float damage, CallbackInfoReturnable<java.util.Optional<Float>> cir) {
    //$$     if (cir.getReturnValue().isPresent() && (Object) this instanceof ServerPlayer player) {
    //#else
    private void mwt$blocked(ServerLevel level, DamageSource source, float damage, CallbackInfoReturnable<Float> cir) {
        if (cir.getReturnValueF() > 0 && (Object) this instanceof ServerPlayer player) {
    //#endif
            MobsWorkTogether.blocked(player, source);
        }
    }
    //#else
    //$$ @Inject(method = "hurt", at = @At("RETURN"))
    //$$ private void mwt$hurt(DamageSource source, float damage, CallbackInfoReturnable<Boolean> cir) {
    //$$     if (cir.getReturnValueZ()) {
    //$$         MobsWorkTogether.hurt((LivingEntity) (Object) this, source, damage);
    //$$     }
    //$$ }
    //$$
    //$$ @Inject(method = "hurt", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/LivingEntity;hurtCurrentlyUsedShield(F)V"))
    //$$ private void mwt$blocked(DamageSource source, float damage, CallbackInfoReturnable<Boolean> cir) {
    //$$     if ((Object) this instanceof ServerPlayer player) {
    //$$         MobsWorkTogether.blocked(player, source);
    //$$     }
    //$$ }
    //#endif

    @Inject(method = "die", at = @At("HEAD"))
    private void mwt$died(DamageSource source, CallbackInfo ci) {
        if (!this.dead) {
            MobsWorkTogether.died((LivingEntity) (Object) this, source);
        }
    }
}
