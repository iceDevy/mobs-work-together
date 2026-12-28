package com.nicvxz.mobsworktogether.mixin;

import com.nicvxz.mobsworktogether.play.Show;
import com.nicvxz.mobsworktogether.team.Member;
import com.nicvxz.mobsworktogether.team.TeamMob;
import net.minecraft.world.entity.Mob;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(Mob.class)
public abstract class MobMixin implements TeamMob {
    @Unique
    private Member mwt$member;
    @Unique
    private long mwt$busyUntil;

    @Inject(method = "isSunBurnTick", at = @At("HEAD"), cancellable = true)
    private void mwt$noSunburn(CallbackInfoReturnable<Boolean> cir) {
        if (Show.isCast((Mob) (Object) this)) {
            cir.setReturnValue(false);
        }
    }

    @Override
    public Member mobsworktogether$member() {
        return this.mwt$member;
    }

    @Override
    public void mobsworktogether$member(Member member) {
        this.mwt$member = member;
    }

    @Override
    public long mobsworktogether$busyUntil() {
        return this.mwt$busyUntil;
    }

    @Override
    public void mobsworktogether$busyUntil(long time) {
        this.mwt$busyUntil = time;
    }
}
