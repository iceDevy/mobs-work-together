//#if MC < 12111
//$$ package com.nicvxz.mobsworktogether.mixin;
//$$
//$$ import com.nicvxz.mobsworktogether.team.FarSight;
//$$ import net.minecraft.world.entity.ai.navigation.PathNavigation;
//$$ import org.spongepowered.asm.mixin.Mixin;
//$$ import org.spongepowered.asm.mixin.Unique;
//$$ import org.spongepowered.asm.mixin.injection.At;
//$$ import org.spongepowered.asm.mixin.injection.ModifyVariable;
//$$
//$$ @Mixin(PathNavigation.class)
//$$ public abstract class PathNavigationMixin implements FarSight {
//$$     @Unique
//$$     private boolean mwt$far;
//$$
//$$     @Override
//$$     public void mobsworktogether$lookFar(boolean yes) {
//$$         this.mwt$far = yes;
//$$     }
//$$
//$$     @ModifyVariable(method = "createPath(Ljava/util/Set;IZIF)Lnet/minecraft/world/level/pathfinder/Path;", at = @At("HEAD"), argsOnly = true)
//$$     private float mwt$lookFar(float range) {
//$$         return this.mwt$far ? Math.max(range, 64) : range;
//$$     }
//$$ }
//#endif
