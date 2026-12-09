package dev.local.mobtracker;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Pinyin matching so "shilaimu", "slm" or "nianyeqiu" can find 史莱姆 / 黏(粘)液球.
 * The bundled table has every CJK ideograph with up to three readings; polyphonic
 * characters are expanded into a few candidate spellings (capped) before matching.
 */
public final class Pinyin {
    private static final int MAX_VARIANTS = 8;

    private static Map<Character, String[]> table;
    private static final Map<String, List<String>> FULL_CACHE = new HashMap<>();
    private static final Map<String, List<String>> INITIAL_CACHE = new HashMap<>();

    private Pinyin() {
    }

    private static synchronized Map<Character, String[]> table() {
        if (table != null) {
            return table;
        }
        Map<Character, String[]> loaded = new HashMap<>();
        try (InputStream in = Pinyin.class.getResourceAsStream("/assets/mobtracker/pinyin.json")) {
            if (in != null) {
                JsonObject root = JsonParser.parseReader(
                        new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject();
                for (var entry : root.entrySet()) {
                    String key = entry.getKey();
                    if (key.length() == 1) {
                        loaded.put(key.charAt(0), entry.getValue().getAsString().split("\\|"));
                    }
                }
            }
        } catch (Throwable ignored) {
        }
        table = loaded;
        return table;
    }

    private static String[] readings(char c) {
        if (c >= 0x4e00 && c <= 0x9fff) {
            return table().getOrDefault(c, new String[0]);
        }
        if ((c >= 'a' && c <= 'z') || (c >= '0' && c <= '9')) {
            return new String[]{String.valueOf(c)};
        }
        return new String[0];
    }

    private static List<String> variants(String text, boolean initials) {
        Map<String, List<String>> cache = initials ? INITIAL_CACHE : FULL_CACHE;
        List<String> cached = cache.get(text);
        if (cached != null) {
            return cached;
        }
        List<String> current = new ArrayList<>();
        current.add("");
        for (char c : text.toLowerCase().toCharArray()) {
            String[] read = readings(c);
            if (read.length == 0) {
                continue;
            }
            List<String> next = new ArrayList<>();
            for (String prefix : current) {
                for (String r : read) {
                    next.add(prefix + (initials ? r.substring(0, 1) : r));
                    if (next.size() >= MAX_VARIANTS) {
                        break;
                    }
                }
                if (next.size() >= MAX_VARIANTS) {
                    break;
                }
            }
            current = next;
        }
        if (cache.size() < 5000) {
            cache.put(text, current);
        }
        return current;
    }

    public static synchronized int tableSize() {
        return table().size();
    }

    /** True when the name contains the filter as plain text, pinyin or pinyin initials. */
    public static boolean matches(String name, String filter) {
        if (filter == null || filter.isEmpty()) {
            return true;
        }
        String f = filter.toLowerCase();
        if (name.toLowerCase().contains(f)) {
            return true;
        }
        for (String variant : variants(name, false)) {
            if (variant.contains(f)) {
                return true;
            }
        }
        for (String variant : variants(name, true)) {
            if (variant.contains(f)) {
                return true;
            }
        }
        return false;
    }
}
