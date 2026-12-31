package com.nicvxz.mobsworktogether.mixin;

import com.nicvxz.mobsworktogether.Config;
import com.nicvxz.mobsworktogether.play.PlayType;
import com.nicvxz.mobsworktogether.wild.Wild;
import net.minecraft.world.entity.ai.goal.FollowParentGoal;
import net.minecraft.world.entity.animal.Animal;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(FollowParentGoal.class)
public abstract class FollowParentGoalMixin {
    @Shadow
    @Final
    private Animal animal;
    @Shadow
    private Animal parent;
    @Shadow
    @Final
    private double speedModifier;
    @Unique
    private boolean mwt$inLine;
    @Unique
    private int mwt$nextPath;
    @Unique
    private int mwt$lookAgain;

    @Unique
    private double mwt$gap() {
        double gap = this.animal.getBbWidth() + 0.85;
        return gap * gap;
    }

    @Inject(method = "canUse", at = @At("HEAD"), cancellable = true)
    private void mwt$lineUp(CallbackInfoReturnable<Boolean> cir) {
        if (this.animal.tickCount < this.mwt$lookAgain) {
            if (this.mwt$inLine) {
                cir.setReturnValue(this.parent != null && this.parent.isAlive() && this.animal.distanceToSqr(this.parent) > this.mwt$gap());
            }
            return;
        }
        this.mwt$inLine = false;
        if (this.animal.getAge() < 0 && Config.enabled && Config.on(PlayType.SINGLE_FILE)) {
            Animal ahead = Wild.inFrontOf(this.animal);
            this.mwt$lookAgain = this.animal.tickCount + (ahead == null ? 30 : 12) + this.animal.getRandom().nextInt(6);
            if (ahead != null) {
                this.parent = ahead;
                this.mwt$inLine = true;
                this.mwt$nextPath = 0;
                cir.setReturnValue(this.animal.distanceToSqr(ahead) > this.mwt$gap());
            }
        }
    }

    @Inject(method = "canContinueToUse", at = @At("HEAD"), cancellable = true)
    private void mwt$stayInLine(CallbackInfoReturnable<Boolean> cir) {
        if (this.mwt$inLine) {
            double far = this.parent == null ? 0 : this.animal.distanceToSqr(this.parent);
            cir.setReturnValue(this.animal.getAge() < 0 && far > this.mwt$gap() && far < 256 && this.parent.isAlive());
        }
    }

    @Inject(method = "tick", at = @At("HEAD"), cancellable = true)
    private void mwt$walkInLine(CallbackInfo ci) {
        if (this.mwt$inLine) {
            if (--this.mwt$nextPath <= 0) {
                this.mwt$nextPath = 3;
                double far = this.animal.distanceToSqr(this.parent);
                this.animal.getNavigation().moveTo(this.parent, this.speedModifier * (far > 9 ? 1.35 : 1.08));
            }
            ci.cancel();
        }
    }
}
