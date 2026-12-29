package com.nicvxz.mobsworktogether.mixin;

import com.nicvxz.mobsworktogether.MobsWorkTogether;
//#if MC < 12101
//$$ import com.nicvxz.mobsworktogether.team.Traveller;
//$$ import net.minecraft.network.protocol.game.ServerboundClientInformationPacket;
//$$ import net.minecraft.world.phys.Vec3;
//$$ import org.spongepowered.asm.mixin.Unique;
//#endif
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ServerPlayer.class)
//#if MC >= 12101
public abstract class ServerPlayerMixin {
//#else
//$$ public abstract class ServerPlayerMixin implements Traveller {
//$$     @Unique
//$$     private Vec3 mwt$last;
//$$     @Unique
//$$     private Vec3 mwt$movement = Vec3.ZERO;
//$$     @Unique
//$$     private String mwt$language = "en_us";
//$$
//$$     @Inject(method = "tick", at = @At("HEAD"))
//$$     private void mwt$move(CallbackInfo ci) {
//$$         Vec3 now = ((ServerPlayer) (Object) this).position();
//$$         this.mwt$movement = this.mwt$last == null || this.mwt$last.distanceToSqr(now) > 16 ? Vec3.ZERO : now.subtract(this.mwt$last);
//$$         this.mwt$last = now;
//$$     }
//$$
//$$     @Inject(method = "updateOptions", at = @At("HEAD"))
//$$     private void mwt$options(ServerboundClientInformationPacket packet, CallbackInfo ci) {
//$$         this.mwt$language = packet.language();
//$$     }
//$$
//$$     @Override
//$$     public Vec3 mobsworktogether$movement() {
//$$         return this.mwt$movement;
//$$     }
//$$
//$$     @Override
//$$     public String mobsworktogether$language() {
//$$         return this.mwt$language;
//$$     }
//$$
//#endif
    @Inject(method = "die", at = @At("HEAD"))
    private void mwt$died(DamageSource source, CallbackInfo ci) {
        MobsWorkTogether.playerDied((ServerPlayer) (Object) this, source);
    }
}
