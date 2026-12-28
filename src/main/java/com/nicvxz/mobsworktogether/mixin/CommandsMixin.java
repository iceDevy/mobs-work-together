package com.nicvxz.mobsworktogether.mixin;

import com.mojang.brigadier.CommandDispatcher;
import com.nicvxz.mobsworktogether.TeamCommand;
import net.minecraft.commands.CommandBuildContext;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Commands.class)
public abstract class CommandsMixin {
    //#if MC >= 260400
    //$$ @Inject(method = "registerVanillaCommands", at = @At("TAIL"))
    //$$ private static void mwt$register(CommandDispatcher<CommandSourceStack> dispatcher, Commands.CommandSelection selection, CommandBuildContext context, CallbackInfo ci) {
    //$$     TeamCommand.register(dispatcher);
    //$$ }
    //#else
    @Shadow
    @Final
    private CommandDispatcher<CommandSourceStack> dispatcher;

    @Inject(method = "<init>", at = @At("TAIL"))
    private void mwt$register(Commands.CommandSelection selection, CommandBuildContext context, CallbackInfo ci) {
        TeamCommand.register(this.dispatcher);
    }
    //#endif
}
