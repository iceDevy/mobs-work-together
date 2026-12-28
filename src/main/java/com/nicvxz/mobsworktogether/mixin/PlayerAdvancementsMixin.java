package com.nicvxz.mobsworktogether.mixin;

import com.nicvxz.mobsworktogether.team.Playbook;
import java.util.Collection;
import java.util.List;
import net.minecraft.advancements.AdvancementHolder;
//#if MC >= 260300
import net.minecraft.network.protocol.game.ClientboundUpdateAdvancementsPacket.PositionedAdvancement;
//#endif
import net.minecraft.server.PlayerAdvancements;
import net.minecraft.server.level.ServerPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

@Mixin(PlayerAdvancements.class)
public abstract class PlayerAdvancementsMixin {
    @Shadow
    private ServerPlayer player;

    //#if MC >= 260300
    @ModifyArg(method = "flushDirty", at = @At(value = "INVOKE", target = "Lnet/minecraft/network/protocol/game/ClientboundUpdateAdvancementsPacket;<init>(ZLjava/util/List;Ljava/util/Set;Ljava/util/Map;Z)V"), index = 1)
    private List<PositionedAdvancement> mwt$translate(List<PositionedAdvancement> added) {
        return added.stream().map(a -> Playbook.translate(a, this.player)).toList();
    }
    //#elif MC >= 12111
    //$$ @ModifyArg(method = "flushDirty", at = @At(value = "INVOKE", target = "Lnet/minecraft/network/protocol/game/ClientboundUpdateAdvancementsPacket;<init>(ZLjava/util/Collection;Ljava/util/Set;Ljava/util/Map;Z)V"), index = 1)
    //$$ private Collection<AdvancementHolder> mwt$translate(Collection<AdvancementHolder> added) {
    //$$     return added.stream().map(a -> Playbook.translate(a, this.player)).toList();
    //$$ }
    //#else
    //$$ @ModifyArg(method = "flushDirty", at = @At(value = "INVOKE", target = "Lnet/minecraft/network/protocol/game/ClientboundUpdateAdvancementsPacket;<init>(ZLjava/util/Collection;Ljava/util/Set;Ljava/util/Map;)V"), index = 1)
    //$$ private Collection<AdvancementHolder> mwt$translate(Collection<AdvancementHolder> added) {
    //$$     return added.stream().map(a -> Playbook.translate(a, this.player)).toList();
    //$$ }
    //#endif
}
