package com.nicvxz.mobsworktogether.team;

import com.nicvxz.mobsworktogether.Config;
import com.nicvxz.mobsworktogether.MobsWorkTogether;
import com.nicvxz.mobsworktogether.play.PlayType;
import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Properties;
import java.util.UUID;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.storage.LevelResource;

public final class Habits {
    public enum Style {
        BOW("shooting from far away", 8),
        SHIELD("hiding behind a shield", 6),
        SWORD("fighting up close", 24),
        HEIGHT("standing up high", 6),
        SHELTER("locking yourself in", 6);

        public final String text;
        public final int enough;

        Style(String text, int enough) {
            this.text = text;
            this.enough = enough;
        }
    }

    private static final double MOST = 60;
    private static final Map<UUID, double[]> KNOWN = new HashMap<>();
    private static final Map<UUID, UUID> RIVALS = new HashMap<>();
    private static Path file;
    private static boolean changed;
    private static int saves;
    private static int written;

    private Habits() {}

    public static void open(MinecraftServer server) {
        file = server.getWorldPath(LevelResource.ROOT).resolve("data").resolve(MobsWorkTogether.ID + "_habits.properties");
        KNOWN.clear();
        RIVALS.clear();
        changed = false;
        if (!Files.exists(file)) {
            return;
        }
        Properties p = new Properties();
        try (Reader r = Files.newBufferedReader(file)) {
            p.load(r);
            for (String key : p.stringPropertyNames()) {
                String value = p.getProperty(key).trim();
                if (key.startsWith("rival.")) {
                    RIVALS.put(UUID.fromString(key.substring(6)), UUID.fromString(value));
                    continue;
                }
                String[] parts = value.split(",");
                double[] v = new double[Style.values().length];
                for (int i = 0; i < v.length && i < parts.length; i++) {
                    v[i] = Math.max(0, Math.min(MOST, Double.parseDouble(parts[i])));
                }
                KNOWN.put(UUID.fromString(key), v);
            }
        } catch (IOException | IllegalArgumentException e) {
            MobsWorkTogether.LOG.warn("Could not read {}, the mobs start learning again", file, e);
        }
    }

    public static void save() {
        if (changed && file != null) {
            Path to = file;
            Properties p = collect();
            int number = ++saves;
            Thread t = new Thread(() -> write(to, p, number), "Mobs Work Together saves");
            t.setDaemon(true);
            t.start();
        }
    }

    private static Properties collect() {
        changed = false;
        Properties p = new Properties();
        KNOWN.forEach((id, v) -> {
            StringBuilder s = new StringBuilder();
            for (double d : v) {
                s.append(s.isEmpty() ? "" : ",").append(String.format(Locale.ROOT, "%.2f", d));
            }
            p.setProperty(id.toString(), s.toString());
        });
        RIVALS.forEach((player, mob) -> p.setProperty("rival." + player, mob.toString()));
        return p;
    }

    private static synchronized void write(Path to, Properties p, int number) {
        if (number < written) {
            return;
        }
        written = number;
        try {
            Files.createDirectories(to.getParent());
            try (Writer w = Files.newBufferedWriter(to)) {
                p.store(w, "What the mobs learned about each player. Delete this file and they start again");
            }
        } catch (IOException e) {
            MobsWorkTogether.LOG.warn("Could not save {}", to, e);
        }
    }

    public static void close() {
        if (changed && file != null) {
            write(file, collect(), ++saves);
        }
        KNOWN.clear();
        RIVALS.clear();
        file = null;
    }

    public static void note(ServerPlayer player, Style style, double amount) {
        if (!Config.on(PlayType.LEARNING)) {
            return;
        }
        double[] v = KNOWN.computeIfAbsent(player.getUUID(), u -> new double[Style.values().length]);
        boolean before = v[style.ordinal()] >= style.enough;
        for (int i = 0; i < v.length; i++) {
            v[i] = i == style.ordinal() ? Math.min(MOST, v[i] + amount) : v[i] * 0.985;
        }
        changed = true;
        if (!before && v[style.ordinal()] >= style.enough) {
            Playbook.seen(player, PlayType.LEARNING);
        }
    }

    public static boolean knows(ServerPlayer player, Style style) {
        double[] v = KNOWN.get(player.getUUID());
        return v != null && Config.on(PlayType.LEARNING) && v[style.ordinal()] >= style.enough;
    }

    public static double level(ServerPlayer player, Style style) {
        double[] v = KNOWN.get(player.getUUID());
        return v == null ? 0 : Math.min(1, v[style.ordinal()] / style.enough);
    }

    public static void forget(ServerPlayer player) {
        KNOWN.remove(player.getUUID());
        changed = true;
    }

    public static UUID rival(ServerPlayer player) {
        return RIVALS.get(player.getUUID());
    }

    public static void rival(ServerPlayer player, UUID mob) {
        if (mob == null) {
            RIVALS.remove(player.getUUID());
        } else {
            RIVALS.put(player.getUUID(), mob);
        }
        changed = true;
    }

    static double luck(ServerPlayer player, PlayType type) {
        double luck = 1;
        if (knows(player, Style.BOW)) {
            luck *= switch (type) {
                case BOMB_ESCORT, SPECIAL_DELIVERY, BODYGUARD, PEEKABOO, SMOKE_SCREEN -> 2;
                default -> 1;
            };
        }
        if (knows(player, Style.SHIELD)) {
            luck *= switch (type) {
                case GUARD_BREAK -> 3;
                case SPECIAL_DELIVERY -> 1.8;
                case FAKE_SHOT, OVERHEAD, ANKLE_BREAKER, AIR_STRIKE -> 2;
                case VOLLEY, BABY_TOSS, FIRING_LINE -> 0.5;
                default -> 1;
            };
        }
        if (knows(player, Style.SWORD)) {
            luck *= switch (type) {
                case PLAY_DEAD, HIGH_GROUND, WITCH_DOCTOR, FEINT, ANKLE_BREAKER, AIR_STRIKE, HOG_RIDER -> 2;
                default -> 1;
            };
        }
        if (knows(player, Style.HEIGHT)) {
            luck *= switch (type) {
                case DEAD_LADDER, AIRLIFT, DIVE_BOMB, HIGH_GROUND -> 2;
                default -> 1;
            };
        }
        if (knows(player, Style.SHELTER)) {
            luck *= switch (type) {
                case BREACH, DOOR_KNOCK -> 2;
                default -> 1;
            };
        }
        return luck;
    }
}
