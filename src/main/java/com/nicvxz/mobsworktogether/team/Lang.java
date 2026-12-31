package com.nicvxz.mobsworktogether.team;

import com.google.gson.Gson;
import com.google.gson.reflect.TypeToken;
import com.nicvxz.mobsworktogether.Compat;
import com.nicvxz.mobsworktogether.MobsWorkTogether;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;

public final class Lang {
    private static final String ENGLISH = "en_us";
    private static final Map<String, Map<String, String>> LOADED = new ConcurrentHashMap<>();

    private Lang() {}

    public static String of(ServerPlayer player) {
        return player == null ? ENGLISH : Compat.language(player).toLowerCase(Locale.ROOT);
    }

    static void prepare(ServerPlayer player) {
        table(of(player));
    }

    private static Map<String, String> table(String language) {
        if (LOADED.size() > 200) {
            LOADED.clear();
        }
        return LOADED.computeIfAbsent(language, l -> {
            Map<String, String> t = read(l);
            if (t == null && l.indexOf('_') > 0) {
                t = switch (l.substring(0, l.indexOf('_'))) {
                    case "es" -> read("es_es");
                    case "pt" -> read("pt_br");
                    case "de" -> read("de_de");
                    case "fr" -> read("fr_fr");
                    case "zh" -> read("zh_cn");
                    default -> null;
                };
            }
            return t == null ? new HashMap<>() : t;
        });
    }

    private static Map<String, String> read(String language) {
        if (!language.matches("[a-z0-9_]{2,16}")) {
            return null;
        }
        try (InputStream in = Lang.class.getResourceAsStream("/assets/" + MobsWorkTogether.ID + "/lang/" + language + ".json")) {
            return in == null ? null : new Gson().fromJson(new InputStreamReader(in, StandardCharsets.UTF_8), new TypeToken<Map<String, String>>() {}.getType());
        } catch (IOException | RuntimeException e) {
            MobsWorkTogether.LOG.warn("Could not read language {}", language, e);
            return null;
        }
    }

    public static String find(String language, String key) {
        String s = table(language).get(key);
        return s != null || language.equals(ENGLISH) ? s : table(ENGLISH).get(key);
    }

    public static String get(String language, String key, Object... args) {
        String s = find(language, key);
        if (s == null) {
            return key;
        }
        return args.length == 0 ? s : String.format(Locale.ROOT, s, args);
    }

    public static Component text(ServerPlayer player, String key, Object... args) {
        return Component.literal(get(of(player), key, args));
    }

    static String variant(String language, String key, int roll) {
        Map<String, String> t = table(language);
        if (!t.containsKey(key + ".1")) {
            t = table(ENGLISH);
        }
        int n = 0;
        while (t.containsKey(key + "." + (n + 1))) {
            n++;
        }
        return n == 0 ? key : t.get(key + "." + (1 + Math.floorMod(roll, n)));
    }

    static int roll(RandomSource random) {
        return random.nextInt(1 << 20);
    }
}
