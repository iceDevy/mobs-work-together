package com.nicvxz.mobsworktogether.team;

import com.nicvxz.mobsworktogether.Compat;
import com.nicvxz.mobsworktogether.Config;
import com.nicvxz.mobsworktogether.MobsWorkTogether;
import com.nicvxz.mobsworktogether.play.PlayType;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.minecraft.advancements.Advancement;
import net.minecraft.advancements.AdvancementHolder;
import net.minecraft.advancements.DisplayInfo;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
//#if MC >= 260300
import net.minecraft.network.protocol.game.ClientboundUpdateAdvancementsPacket.PositionedAdvancement;
//#endif
import net.minecraft.server.level.ServerPlayer;

public final class Playbook {
    public static final String CRITERION = "done";
    private static final Map<UUID, Set<PlayType>> SEEN = new HashMap<>();

    private Playbook() {}

    public static void seen(ServerPlayer player, PlayType type) {
        if (player == null || player.isRemoved()) {
            return;
        }
        SEEN.computeIfAbsent(player.getUUID(), u -> EnumSet.noneOf(PlayType.class)).add(type);
        if (Config.playbook && award(player, "seen/" + type.id)) {
            award(player, "root");
            checkGroup(player, type);
        }
    }

    public static void beaten(ServerPlayer player, PlayType type) {
        seen(player, type);
        if (Config.playbook && type.beatable && award(player, "beaten/" + type.id)) {
            checkGroup(player, type);
        }
    }

    public static boolean hasSeen(ServerPlayer player, PlayType type) {
        Set<PlayType> s = SEEN.get(player.getUUID());
        return s != null && s.contains(type) || isDone(player, "seen/" + type.id);
    }

    public static boolean hasBeaten(ServerPlayer player, PlayType type) {
        return isDone(player, "beaten/" + type.id);
    }

    private static void checkGroup(ServerPlayer player, PlayType type) {
        boolean everything = true;
        boolean group = true;
        for (PlayType t : PlayType.values()) {
            if (!(t.beatable ? hasBeaten(player, t) : isDone(player, "seen/" + t.id))) {
                everything = false;
                group &= t.group != type.group;
            }
        }
        if (group) {
            award(player, "group/" + type.group);
        }
        if (everything) {
            award(player, "coach");
        }
    }

    private static AdvancementHolder find(ServerPlayer player, String path) {
        //#if MC >= 12101
        return Compat.level(player).getServer().getAdvancements().get(MobsWorkTogether.id(path));
        //#else
        //$$ return Compat.level(player).getServer().getAdvancements().getAdvancement(MobsWorkTogether.id(path));
        //#endif
    }

    private static boolean isDone(ServerPlayer player, String path) {
        AdvancementHolder a = find(player, path);
        return a != null && player.getAdvancements().getOrStartProgress(a).isDone();
    }

    private static boolean award(ServerPlayer player, String path) {
        AdvancementHolder a = find(player, path);
        if (a == null || !player.getAdvancements().award(a, CRITERION)) {
            return false;
        }
        if (!path.startsWith("seen/") && !path.equals("root") && Compat.announcesAdvancements(Compat.level(player))) {
            for (ServerPlayer reader : player.level().getServer().getPlayerList().getPlayers()) {
                AdvancementHolder page = translate(a, Lang.of(reader));
                //#if MC >= 260300
                page.value().display().ifPresent(d -> reader.sendSystemMessage(d.type().createAnnouncement(page, player)));
                //#elif MC >= 12101
                //$$ page.value().display().ifPresent(d -> reader.sendSystemMessage(d.getType().createAnnouncement(page, player)));
                //#else
                //$$ reader.sendSystemMessage(Component.translatable("chat.type.advancement." + page.getDisplay().getFrame().getName(), player.getDisplayName(), page.getChatComponent()));
                //#endif
            }
        }
        return true;
    }

    public static void forget() {
        SEEN.clear();
    }

    //#if MC >= 260300
    public static PositionedAdvancement translate(PositionedAdvancement in, ServerPlayer player) {
        return in.advancement().id().getNamespace().equals(MobsWorkTogether.ID)
                ? new PositionedAdvancement(translate(in.advancement(), Lang.of(player)), in.x(), in.y()) : in;
    }

    private static AdvancementHolder translate(AdvancementHolder holder, String language) {
        Advancement a = holder.value();
        return new AdvancementHolder(holder.id(), new Advancement(a.parent(), a.display().map(d -> new DisplayInfo(d.icon(), translate(d.title(), language),
                translate(d.description(), language), d.background(), d.type(), d.showToast(), d.announceToChat(), d.hidden())),
                a.rewards(), a.criteria(), a.requirements(), a.sendsTelemetryEvent()));
    }
    //#else
    //$$ public static AdvancementHolder translate(AdvancementHolder in, ServerPlayer player) {
    //#if MC >= 12101
    //$$     return in.id().getNamespace().equals(MobsWorkTogether.ID) ? translate(in, Lang.of(player)) : in;
    //#else
    //$$     return in.getId().getNamespace().equals(MobsWorkTogether.ID) ? translate(in, Lang.of(player)) : in;
    //#endif
    //$$ }
    //$$
    //$$ private static AdvancementHolder translate(AdvancementHolder holder, String language) {
    //#if MC >= 12101
    //$$     Advancement a = holder.value();
    //$$     return new AdvancementHolder(holder.id(), new Advancement(a.parent(), a.display().map(d -> translate(d, language)), a.rewards(), a.criteria(), a.requirements(),
    //$$             a.sendsTelemetryEvent()));
    //#else
    //$$     return new Advancement(holder.getId(), holder.getParent(), holder.getDisplay() == null ? null : translate(holder.getDisplay(), language), holder.getRewards(),
    //$$             holder.getCriteria(), holder.getRequirements(), holder.sendsTelemetryEvent());
    //#endif
    //$$ }
    //$$
    //$$ private static DisplayInfo translate(DisplayInfo d, String language) {
    //#if MC >= 12101
    //$$     DisplayInfo out = new DisplayInfo(d.getIcon(), translate(d.getTitle(), language), translate(d.getDescription(), language), d.getBackground(), d.getType(),
    //#else
    //$$     DisplayInfo out = new DisplayInfo(d.getIcon(), translate(d.getTitle(), language), translate(d.getDescription(), language), d.getBackground(), d.getFrame(),
    //#endif
    //$$             d.shouldShowToast(), d.shouldAnnounceChat(), d.isHidden());
    //$$     out.setLocation(d.getX(), d.getY());
    //$$     return out;
    //$$ }
    //#endif

    private static Component translate(Component c, String language) {
        if (c.getContents() instanceof TranslatableContents t) {
            String s = Lang.find(language, t.getKey());
            if (s != null) {
                return Component.literal(s).withStyle(c.getStyle());
            }
        }
        return c;
    }
}
