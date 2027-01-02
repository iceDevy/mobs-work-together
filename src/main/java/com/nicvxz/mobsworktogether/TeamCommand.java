package com.nicvxz.mobsworktogether;

import com.mojang.brigadier.Command;
import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.nicvxz.mobsworktogether.play.Play;
import com.nicvxz.mobsworktogether.play.PlayType;
import com.nicvxz.mobsworktogether.play.Show;
import com.nicvxz.mobsworktogether.team.Habits;
import com.nicvxz.mobsworktogether.team.Lang;
import com.nicvxz.mobsworktogether.team.Playbook;
import com.nicvxz.mobsworktogether.team.TeamManager;
import java.util.Locale;
import java.util.function.Predicate;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;

public final class TeamCommand {
    private static final Predicate<CommandSourceStack> CHEATS = Compat.operators();
    private static final Predicate<CommandSourceStack> SETTINGS = s -> CHEATS.test(s) || Compat.ownsWorld(s);

    private TeamCommand() {}

    public static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
        LiteralArgumentBuilder<CommandSourceStack> root = Commands.literal("mwt").executes(TeamCommand::status);
        root.then(Commands.literal("on").executes(setting(c -> enable(c, true))));
        root.then(Commands.literal("off").executes(setting(c -> enable(c, false))));
        root.then(Commands.literal("reload").executes(setting(c -> {
            Config.reload();
            return say(c, "Settings loaded again from the file.");
        })));
        LiteralArgumentBuilder<CommandSourceStack> intensity = Commands.literal("intensity");
        for (Config.Intensity i : Config.Intensity.values()) {
            intensity.then(Commands.literal(lower(i)).executes(setting(c -> {
                Config.intensity = i;
                Config.save();
                return say(c, "Intensity: " + lower(i));
            })));
        }
        root.then(intensity);
        root.then(Commands.literal("sounds").then(Commands.literal("on").executes(setting(c -> sounds(c, true)))).then(Commands.literal("off").executes(setting(c -> sounds(c, false)))));
        root.then(Commands.literal("houses").then(Commands.literal("safe").executes(setting(c -> houses(c, true)))).then(Commands.literal("attack").executes(setting(c -> houses(c, false)))));
        root.then(Commands.literal("plays").executes(TeamCommand::plays));
        LiteralArgumentBuilder<CommandSourceStack> play = Commands.literal("play");
        LiteralArgumentBuilder<CommandSourceStack> show = Commands.literal("show").executes(TeamCommand::surprise);
        for (PlayType t : PlayType.values()) {
            play.then(Commands.literal(t.id).then(Commands.literal("on").executes(setting(c -> toggle(c, t, true)))).then(Commands.literal("off").executes(setting(c -> toggle(c, t, false)))));
            show.then(Commands.literal(t.id).executes(c -> show(c, t)));
        }
        root.then(Commands.literal("learned").executes(TeamCommand::learned).then(Commands.literal("forget").executes(setting(c -> {
            Habits.forget(c.getSource().getPlayerOrException());
            return say(c, "The mobs forgot how you fight.");
        }))));
        root.then(play);
        root.then(show);
        dispatcher.register(root);
    }

    private static Command<CommandSourceStack> setting(Command<CommandSourceStack> command) {
        return c -> {
            if (SETTINGS.test(c.getSource())) {
                return command.run(c);
            }
            c.getSource().sendFailure(Component.literal("Only the owner of this world or an operator can change that."));
            return 0;
        };
    }

    private static String lower(Enum<?> e) {
        return e.name().toLowerCase(Locale.ROOT);
    }

    private static int say(CommandContext<CommandSourceStack> c, String text) {
        c.getSource().sendSuccess(() -> Component.literal(text), true);
        return 1;
    }

    private static int enable(CommandContext<CommandSourceStack> c, boolean on) {
        if (!on) {
            MobsWorkTogether.letEverybodyGo();
        }
        Config.enabled = on;
        Config.save();
        return say(c, on ? "Mobs work together again." : "Every mob is on its own now, like in the normal game.");
    }

    private static int sounds(CommandContext<CommandSourceStack> c, boolean on) {
        Config.sounds = on;
        Config.save();
        return say(c, on ? "You can hear them coming again." : "No more warning sounds.");
    }

    private static int houses(CommandContext<CommandSourceStack> c, boolean safe) {
        Config.spareHomes = safe;
        Config.save();
        return say(c, safe ? "Houses are safe. Creepers only open quick shelters of dirt, sand or leaves." : "No house is safe now. Creepers may come for your walls. /mwt houses safe stops it.");
    }

    private static int toggle(CommandContext<CommandSourceStack> c, PlayType t, boolean on) {
        Config.set(t, on);
        Config.save();
        return say(c, title(c, t) + (on ? " is on." : " is off."));
    }

    private static boolean noCheats(CommandContext<CommandSourceStack> c) {
        if (CHEATS.test(c.getSource())) {
            return false;
        }
        c.getSource().sendFailure(Component.literal("/mwt show spawns mobs, so it needs cheats. Everything else works without them."));
        return true;
    }

    private static int show(CommandContext<CommandSourceStack> c, PlayType t) throws CommandSyntaxException {
        if (noCheats(c)) {
            return 0;
        }
        ServerPlayer player = c.getSource().getPlayerOrException();
        String missing = Show.start(player, t);
        if (missing != null) {
            c.getSource().sendFailure(Component.literal(missing));
            return 0;
        }
        c.getSource().sendSuccess(() -> Component.literal(title(c, t) + ": watch!"), false);
        return 1;
    }

    private static int surprise(CommandContext<CommandSourceStack> c) throws CommandSyntaxException {
        if (noCheats(c)) {
            return 0;
        }
        String missing = "Every play is switched off. Use /mwt plays";
        for (PlayType t : Show.ideas(c.getSource().getPlayerOrException())) {
            missing = Show.start(c.getSource().getPlayerOrException(), t);
            if (missing == null) {
                c.getSource().sendSuccess(() -> Component.literal(title(c, t) + ": watch!"), false);
                return 1;
            }
        }
        c.getSource().sendFailure(Component.literal(missing));
        return 0;
    }

    private static String title(CommandContext<CommandSourceStack> c, PlayType t) {
        return Lang.get(Lang.of(c.getSource().getPlayer()), "mwt.play." + t.id);
    }

    private static int status(CommandContext<CommandSourceStack> c) {
        CommandSourceStack s = c.getSource();
        int teams = 0;
        int members = 0;
        StringBuilder running = new StringBuilder();
        for (ServerLevel level : s.getServer().getAllLevels()) {
            TeamManager m = TeamManager.of(level);
            for (var t : m.teams()) {
                teams++;
                members += t.size();
            }
            for (Play p : m.running()) {
                running.append(running.isEmpty() ? "" : ", ").append(title(c, p.type));
            }
        }
        MutableComponent text = Component.literal("Mobs Work Together").withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD)
                .append(plain("\n" + (Config.enabled ? "On" : "Off") + ", " + lower(Config.intensity) + ", sounds " + (Config.sounds ? "on" : "off")))
                .append(plain("\nTeams: " + teams + " with " + members + " mobs" + (running.isEmpty() ? "" : "\nRight now: " + running)));
        if (!SETTINGS.test(s)) {
            s.sendSuccess(() -> text.append(Component.literal("\n")).append(button("[Learned]", "/mwt learned", "What the mobs know about you")), false);
            return members;
        }
        text.append(Component.literal("\n"))
                .append(button("[Plays]", "/mwt plays", "Every play, and switches for each"))
                .append(plain(" ")).append(button("[Chill]", "/mwt intensity chill", "Smaller teams, long breaks"))
                .append(plain(" ")).append(button("[Normal]", "/mwt intensity normal", "The way it was made to be"))
                .append(plain(" ")).append(button("[Brutal]", "/mwt intensity brutal", "Bigger teams, short breaks"));
        s.sendSuccess(() -> text, false);
        return members;
    }

    private static MutableComponent plain(String s) {
        return Component.literal(s).withStyle(style -> style.withColor(ChatFormatting.WHITE).withBold(false));
    }

    private static MutableComponent button(String label, String command, String tip) {
        return Component.literal(label).withStyle(style -> style.withBold(false).withColor(ChatFormatting.AQUA).withClickEvent(Compat.run(command))
                .withHoverEvent(Compat.tip(Component.literal(tip))));
    }

    private static int learned(CommandContext<CommandSourceStack> c) throws CommandSyntaxException {
        ServerPlayer player = c.getSource().getPlayerOrException();
        MutableComponent text = Component.literal("What the mobs learned about you").withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD);
        for (Habits.Style style : Habits.Style.values()) {
            int full = (int) Math.floor(Habits.level(player, style) * 10);
            text.append(plain("\n"));
            text.append(Component.literal("|".repeat(full)).withStyle(s -> s.withBold(false).withColor(full == 10 ? ChatFormatting.RED : ChatFormatting.YELLOW)));
            text.append(Component.literal("|".repeat(10 - full)).withStyle(s -> s.withBold(false).withColor(ChatFormatting.DARK_GRAY)));
            text.append(plain(" " + style.text));
        }
        c.getSource().sendSuccess(() -> text, false);
        return 1;
    }

    private static int plays(CommandContext<CommandSourceStack> c) {
        ServerPlayer player = c.getSource().getPlayer();
        String l = Lang.of(player);
        boolean settings = SETTINGS.test(c.getSource());
        boolean cheats = CHEATS.test(c.getSource());
        MutableComponent text = Component.literal("Plays").withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD);
        String group = "";
        for (PlayType t : PlayType.values()) {
            if (!t.group.equals(group) && t.isWild()) {
                text.append(plain("\n"));
            }
            group = t.group;
            boolean on = Config.on(t);
            text.append(plain("\n"));
            text.append((settings ? button(on ? "[on]" : "[off]", "/mwt play " + t.id + (on ? " off" : " on"), on ? "Switch it off" : "Switch it on") : plain(on ? "[on]" : "[off]"))
                    .withStyle(on ? ChatFormatting.GREEN : ChatFormatting.RED));
            text.append(plain(" "));
            boolean seen = player != null && Playbook.hasSeen(player, t);
            text.append(Component.literal(Lang.get(l, "mwt.play." + t.id)).withStyle(style -> style.withBold(false).withColor(seen ? ChatFormatting.WHITE : ChatFormatting.GRAY)
                    .withHoverEvent(Compat.tip(Component.literal(Lang.get(l, "mwt.play." + t.id + ".text"))))));
            if (cheats) {
                text.append(plain(" "));
                text.append(button("[show]", "/mwt show " + t.id, "Spawns the mobs for it in front of you"));
            }
        }
        c.getSource().sendSuccess(() -> text, false);
        return PlayType.values().length;
    }
}
