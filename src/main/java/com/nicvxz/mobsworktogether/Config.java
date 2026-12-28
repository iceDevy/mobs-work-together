package com.nicvxz.mobsworktogether;

import com.nicvxz.mobsworktogether.play.PlayType;
import java.io.IOException;
import java.io.Reader;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.EnumSet;
import java.util.Locale;
import java.util.Properties;
import java.util.Set;

public final class Config {
    public enum Intensity {
        CHILL(0.55, 1.8),
        NORMAL(1.0, 1.0),
        BRUTAL(1.6, 0.55);

        public final double crowd;
        public final double breaks;

        Intensity(double crowd, double breaks) {
            this.crowd = crowd;
            this.breaks = breaks;
        }
    }

    public static boolean enabled = true;
    public static Intensity intensity = Intensity.NORMAL;
    public static boolean sounds = true;
    public static boolean playbook = true;
    public static boolean flags = true;
    public static boolean spareHomes = true;
    public static int ladderHeight = 5;
    public static int teamSize = 24;
    public static int hearing = 100;
    public static boolean waves = true;
    private static final Set<PlayType> OFF = EnumSet.noneOf(PlayType.class);
    private static Path file;

    private Config() {}

    public static boolean on(PlayType type) {
        return !OFF.contains(type);
    }

    public static void set(PlayType type, boolean on) {
        if (on) {
            OFF.remove(type);
        } else {
            OFF.add(type);
        }
    }

    public static void load(Path dir) {
        file = dir.resolve(MobsWorkTogether.ID + ".properties");
        reload();
    }

    public static void reload() {
        Properties p = new Properties();
        boolean readable = true;
        if (Files.exists(file)) {
            try (Reader r = Files.newBufferedReader(file)) {
                p.load(r);
            } catch (IOException | IllegalArgumentException e) {
                MobsWorkTogether.LOG.warn("Could not read {}, using defaults", file, e);
                readable = false;
            }
        }
        enabled = bool(p, "enabled", true);
        intensity = pick(p, "intensity", Intensity.NORMAL);
        sounds = bool(p, "sounds", true);
        playbook = bool(p, "playbook", true);
        flags = bool(p, "flag_squads", true);
        spareHomes = bool(p, "spare_homes", true);
        ladderHeight = number(p, "dead_ladder_height", 5, 2, 8);
        teamSize = number(p, "team_size", 24, 2, 64);
        hearing = number(p, "hearing_range", 100, 20, 300);
        waves = bool(p, "hearing_waves", true);
        OFF.clear();
        for (PlayType t : PlayType.values()) {
            if (!bool(p, "play." + t.id, true)) {
                OFF.add(t);
            }
        }
        if (readable) {
            save();
        }
    }

    public static void save() {
        StringBuilder s = new StringBuilder();
        s.append("# Mobs Work Together\n# In game: /mwt changes all of this without a restart. After editing this file: /mwt reload\n\n");
        s.append("enabled=").append(enabled).append("\n\n");
        s.append("# chill, normal or brutal: how many mobs answer a call and how long they rest between plays.\n");
        s.append("# It never changes health or damage. The game difficulty also counts.\n");
        s.append("intensity=").append(lower(intensity)).append("\n\n");
        s.append("# Growls, knocks and other sounds when mobs start something together. They are your warning, so better leave them on\n");
        s.append("sounds=").append(sounds).append("\n\n");
        s.append("# The advancement tab that fills up as you meet and beat each play\n");
        s.append("playbook=").append(playbook).append("\n\n");
        s.append("# Big squads get a flag bearer who drops the squad's banner\n");
        s.append("flag_squads=").append(flags).append("\n\n");
        s.append("# true: no team ever brings a creeper near a real house (doors, beds, chests, planks, glass, bricks...) or drops anybody off inside.\n");
        s.append("# Creepers then only open quick shelters of dirt, sand, gravel, leaves or snow\n");
        s.append("spare_homes=").append(spareHomes).append("\n\n");
        s.append("# How high a wall zombies can climb by stacking (2 to 8 blocks)\n");
        s.append("dead_ladder_height=").append(ladderHeight).append("\n\n");
        s.append("# The most mobs that work together against one player\n");
        s.append("team_size=").append(teamSize).append("\n\n");
        s.append("# How far mobs hear you dig, run, open chests and fight, in percent (20 to 300). Steps are silent when you sneak or walk on wool\n");
        s.append("hearing_range=").append(hearing).append("\n\n");
        s.append("# The little wave that runs from a noise to the mob that heard it\n");
        s.append("hearing_waves=").append(waves).append("\n\n");
        s.append("# Each play on its own\n");
        for (PlayType t : PlayType.values()) {
            s.append("play.").append(t.id).append('=').append(on(t)).append('\n');
        }
        try {
            Files.createDirectories(file.getParent());
            if (!Files.exists(file) || !Files.readString(file).equals(s.toString())) {
                Files.writeString(file, s.toString());
            }
        } catch (IOException e) {
            MobsWorkTogether.LOG.warn("Could not write {}", file, e);
        }
    }

    private static String lower(Enum<?> e) {
        return e.name().toLowerCase(Locale.ROOT);
    }

    private static boolean bool(Properties p, String key, boolean def) {
        String v = p.getProperty(key);
        return v == null ? def : def ? !v.trim().equalsIgnoreCase("false") : v.trim().equalsIgnoreCase("true");
    }

    private static int number(Properties p, String key, int def, int min, int max) {
        try {
            return Math.max(min, Math.min(max, Integer.parseInt(p.getProperty(key, "" + def).trim())));
        } catch (NumberFormatException e) {
            return def;
        }
    }

    private static <E extends Enum<E>> E pick(Properties p, String key, E def) {
        try {
            return Enum.valueOf(def.getDeclaringClass(), p.getProperty(key, def.name()).trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException e) {
            return def;
        }
    }
}
