package dev.local.mobtracker;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.fabricmc.loader.api.FabricLoader;
import net.fabricmc.loader.api.ModContainer;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.storage.loot.LootTable;

import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Stream;

/**
 * Builds an item -> mob table by scanning every mod jar (including vanilla) for
 * data/<ns>/loot_table/**.json and parsing the raw JSON. Tag entries are expanded
 * through the item tag registry and nested loot tables are followed recursively.
 */
public final class Drops {
    public record Entry(String itemName, String itemId, String typeName, EntityType<?> type,
                        double chance, int min, int max, double perKill, String extra) {
        /** Merge key: same item with different potion/component data must stay separate. */
        public String key() {
            return itemId + "|" + extra;
        }

        /** Expected yield weighted by how likely the mob is to be encountered. */
        public double score() {
            return perKill * SpawnWeights.of(type);
        }
    }

    private record EntityRef(String ns, String path, String tableId) {
    }

    private static final Map<String, List<Entry>> BY_ITEM = new HashMap<>();
    private static final Map<String, JsonObject> TABLES = new HashMap<>();
    private static final int MAX_DEPTH = 4;
    private static boolean built;
    private static String builtLanguage = "";

    private Drops() {
    }

    public static synchronized boolean isReady() {
        return built;
    }

    public static synchronized void ensureBuilt() {
        String lang = currentLanguage();
        if (built && lang.equals(builtLanguage)) {
            return;
        }
        if (built) {
            // 语言变了：物品名、药水后缀、生物名都要重新按新语言解析
            TABLES.clear();
            BY_ITEM.clear();
        }
        try {
            build();
            built = true;
            builtLanguage = lang;
        } catch (Throwable t) {
            System.out.println("[mobtracker] loot scan failed: " + t);
        }
    }

    private static String currentLanguage() {
        try {
            net.minecraft.client.Minecraft mc = net.minecraft.client.Minecraft.getInstance();
            if (mc != null && mc.getLanguageManager() != null) {
                return mc.getLanguageManager().getSelected();
            }
        } catch (Throwable ignored) {
            // fall through
        }
        return "";
    }

    public static synchronized List<Entry> search(String filter) {
        ensureBuilt();
        String f = filter == null ? "" : filter.trim().toLowerCase();
        List<Entry> out = new ArrayList<>();
        for (List<Entry> list : BY_ITEM.values()) {
            for (Entry e : list) {
                if (f.isEmpty()
                        || Pinyin.matches(e.itemName(), f)
                        || Pinyin.matches(e.typeName(), f)
                        || matchesType(e, f)
                        || e.itemId().toLowerCase().contains(f)) {
                    out.add(e);
                }
            }
        }
        out.sort(Comparator.comparing(Entry::itemName)
                .thenComparing(Comparator.comparingDouble(Entry::score).reversed()));
        return out;
    }


    /** Matches the mob's name in the current game language, or its registry id. */
    private static boolean matchesType(Entry e, String f) {
        EntityType<?> t = e.type();
        if (t == null) {
            return false;
        }
        String lang = t.getDescription().getString().toLowerCase(java.util.Locale.ROOT);
        if (lang.contains(f)) {
            return true;
        }
        var id = BuiltInRegistries.ENTITY_TYPE.getKey(t);
        return id != null && id.getPath().toLowerCase(java.util.Locale.ROOT).contains(f);
    }

    /** All mobs that drop the given item, best expected yield first. */
    public static synchronized List<Entry> forItem(String itemId) {
        ensureBuilt();
        List<Entry> out = new ArrayList<>();
        for (List<Entry> list : BY_ITEM.values()) {
            for (Entry entry : list) {
                if (entry.itemId().equals(itemId)) {
                    out.add(entry);
                }
            }
        }
        out.sort(Comparator.comparingDouble(Entry::score).reversed());
        return out;
    }

    /** All entries whose mob is in the given set of display names. */
    public static synchronized List<Entry> forMobs(java.util.Collection<String> mobNames) {
        ensureBuilt();
        if (mobNames.isEmpty()) {
            return List.of();
        }
        List<Entry> out = new ArrayList<>();
        for (List<Entry> list : BY_ITEM.values()) {
            for (Entry e : list) {
                if (mobNames.contains(e.typeName())) {
                    out.add(e);
                }
            }
        }
        out.sort(Comparator.comparing(Entry::itemName)
                .thenComparing(Comparator.comparingDouble(Entry::perKill).reversed()));
        return out;
    }

    private static void build() {
        TABLES.clear();
        List<EntityRef> refs = new ArrayList<>();
        Map<String, List<Entry>> acc = new HashMap<>();
        int files = 0;

        for (ModContainer mod : FabricLoader.getInstance().getAllMods()) {
            Optional<Path> dataOpt = mod.findPath("data");
            if (dataOpt.isEmpty()) {
                continue;
            }
            List<Path> lootFiles;
            try (Stream<Path> stream = Files.walk(dataOpt.get())) {
                lootFiles = stream.filter(Files::isRegularFile)
                        .filter(p -> {
                            String s = p.toString().replace('\\', '/');
                            return s.contains("/loot_table/") && s.endsWith(".json");
                        })
                        .toList();
            } catch (Throwable t) {
                continue;
            }
            for (Path p : lootFiles) {
                files++;
                String s = p.toString().replace('\\', '/');
                int li = s.indexOf("/loot_table/");
                if (li < 0) {
                    continue;
                }
                String after = s.substring(li + "/loot_table/".length());
                if (!after.endsWith(".json")) {
                    continue;
                }
                String tablePath = after.substring(0, after.length() - ".json".length());
                String before = s.substring(0, li);
                int nsIdx = before.lastIndexOf("/data/");
                String ns = nsIdx >= 0 ? before.substring(nsIdx + "/data/".length()) : "minecraft";
                String tableId = ns + ":" + tablePath;

                try (InputStream in = Files.newInputStream(p)) {
                    JsonObject json = JsonParser.parseReader(
                            new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject();
                    TABLES.put(tableId, json);
                    if (tablePath.startsWith("entities/")) {
                        refs.add(new EntityRef(ns, tablePath.substring("entities/".length()), tableId));
                    }
                } catch (Throwable ignored) {
                    // skip broken json
                }
            }
        }

        int parsed = 0;
        for (EntityRef ref : refs) {
            EntityType<?> type = resolveEntity(ref);
            if (type == null || type.getCategory() == MobCategory.MISC) {
                continue;
            }
            if (parseTable(ref.tableId(), type, acc, 0)) {
                parsed++;
            }
        }

        for (var e : acc.entrySet()) {
            BY_ITEM.computeIfAbsent(e.getKey(), k -> new ArrayList<>()).addAll(e.getValue());
        }
        System.out.println("[mobtracker] jar scan: " + files + " files, " + TABLES.size() + " tables, "
                + parsed + " entity tables, " + BY_ITEM.size() + " items");

        if (BOOTSTRAP_LOG.compareAndSet(false, true) && BY_ITEM.isEmpty()) {
            System.out.println("[mobtracker] no loot data parsed; sample ids: "
                    + TABLES.keySet().stream().findFirst().orElse("<none>"));
        }
    }

    private static final java.util.concurrent.atomic.AtomicBoolean BOOTSTRAP_LOG =
            new java.util.concurrent.atomic.AtomicBoolean(false);

    private static EntityType<?> resolveEntity(EntityRef ref) {
        ResourceLocation id = ResourceLocation.tryParse(ref.ns() + ":" + ref.path());
        if (id != null) {
            Optional<? extends EntityType<?>> opt = BuiltInRegistries.ENTITY_TYPE.getOptional(id);
            if (opt.isPresent()) {
                return opt.get();
            }
        }
        int slash = ref.path().indexOf('/');
        if (slash > 0) {
            ResourceLocation head = ResourceLocation.tryParse(ref.ns() + ":" + ref.path().substring(0, slash));
            if (head != null) {
                Optional<? extends EntityType<?>> opt = BuiltInRegistries.ENTITY_TYPE.getOptional(head);
                if (opt.isPresent()) {
                    return opt.get();
                }
            }
        }
        return null;
    }

    private static boolean parseTable(String tableId, EntityType<?> type, Map<String, List<Entry>> acc, int depth) {
        if (depth > MAX_DEPTH) {
            return false;
        }
        JsonObject table = TABLES.get(tableId);
        if (table == null) {
            return false;
        }
        JsonArray pools = table.getAsJsonArray("pools");
        if (pools == null) {
            return false;
        }
        String mob = type.getDescription().getString();
        boolean any = false;

        for (JsonElement poolEl : pools) {
            if (!poolEl.isJsonObject()) {
                continue;
            }
            JsonObject pool = poolEl.getAsJsonObject();
            JsonArray entries = pool.getAsJsonArray("entries");
            if (entries == null || entries.isEmpty()) {
                continue;
            }
            double rolls = number(pool.get("rolls"), 1.0);
            double poolChance = conditionChance(pool.get("condition"));

            double totalWeight = 0;
            for (JsonElement el : entries) {
                if (el.isJsonObject()) {
                    totalWeight += weight(el.getAsJsonObject());
                }
            }
            if (totalWeight <= 0) {
                continue;
            }

            for (JsonElement el : entries) {
                if (!el.isJsonObject()) {
                    continue;
                }
                JsonObject entry = el.getAsJsonObject();
                String entryType = string(entry, "type");
                if (entryType == null) {
                    continue;
                }
                double chance = weight(entry) / totalWeight * poolChance;
                int[] range = countRange(entry);
                String extra = potionSuffix(entry);

                if (entryType.contains("item")) {
                    String itemId = idOf(entry.get("name"));
                    if (itemId == null) {
                        itemId = idOf(entry.get("item"));
                    }
                    if (itemId != null && itemId.contains(":")) {
                        if (addItem(acc, itemId, mob, type, chance, range, rolls, extra)) {
                            any = true;
                        }
                    }
                } else if (entryType.contains("tag")) {
                    String tagId = string(entry, "name");
                    if (tagId == null) {
                        tagId = string(entry, "id");
                    }
                    if (tagId != null) {
                        List<Item> items = tagItems(tagId);
                        if (!items.isEmpty()) {
                            double each = chance / items.size();
                            for (Item item : items) {
                                String id = BuiltInRegistries.ITEM.getKey(item).toString();
                                if (addItem(acc, id, mob, type, each, range, rolls, extra)) {
                                    any = true;
                                }
                            }
                        }
                    }
                } else if (entryType.contains("loot_table")) {
                    List<String> refs = refsOf(entry.get("value"));
                    if (refs.isEmpty()) {
                        refs = refsOf(entry.get("name"));
                    }
                    for (String ref : refs) {
                        if (parseTable(ref, type, acc, depth + 1)) {
                            any = true;
                        }
                    }
                }
            }
        }
        return any;
    }

    private static boolean addItem(Map<String, List<Entry>> acc, String itemId, String mob, EntityType<?> type,
                                   double chance, int[] range, double rolls, String extra) {
        try {
            Item item = BuiltInRegistries.ITEM.get(ResourceLocation.parse(itemId));
            if (item == null) {
                return false;
            }
            String itemName = new ItemStack(item).getHoverName().getString() + extra;
            double perKill = rolls * chance * ((range[0] + range[1]) / 2.0);
            acc.computeIfAbsent(itemId + "|" + extra, k -> new ArrayList<>())
                    .add(new Entry(itemName, itemId, mob, type, chance, range[0], range[1], perKill, extra));
            return true;
        } catch (Throwable t) {
            return false;
        }
    }

    private static List<String> refsOf(JsonElement el) {
        List<String> out = new ArrayList<>();
        if (el == null) {
            return out;
        }
        if (el.isJsonPrimitive()) {
            out.add(el.getAsString());
        } else if (el.isJsonObject()) {
            String id = idOf(el);
            if (id != null) {
                out.add(id);
            }
        } else if (el.isJsonArray()) {
            for (JsonElement e : el.getAsJsonArray()) {
                String id = idOf(e);
                if (id != null) {
                    out.add(id);
                }
            }
        }
        return out;
    }

    private static List<Item> tagItems(String tagId) {
        List<Item> out = new ArrayList<>();
        try {
            String raw = tagId.startsWith("#") ? tagId.substring(1) : tagId;
            ResourceLocation id = ResourceLocation.tryParse(raw);
            if (id == null) {
                return out;
            }
            TagKey<Item> key = TagKey.create(Registries.ITEM, id);
            var tag = BuiltInRegistries.ITEM.getTag(key);
            if (tag.isPresent()) {
                for (Holder<Item> holder : tag.get()) {
                    out.add(holder.value());
                }
            }
        } catch (Throwable ignored) {
        }
        return out;
    }

    /** Chance multiplier coming from pool conditions (random_chance / all_of). */
    private static double conditionChance(JsonElement condition) {
        if (condition == null) {
            return 1.0;
        }
        try {
            if (condition.isJsonArray()) {
                double m = 1.0;
                for (JsonElement e : condition.getAsJsonArray()) {
                    m *= conditionChance(e);
                }
                return m;
            }
            if (!condition.isJsonObject()) {
                return 1.0;
            }
            JsonObject o = condition.getAsJsonObject();
            String type = string(o, "type");
            if (type == null) {
                return 1.0;
            }
            if (type.contains("random_chance")) {
                JsonElement ch = o.get("chance");
                if (ch != null && ch.isJsonPrimitive()) {
                    return clamp01(ch.getAsDouble());
                }
                JsonElement un = o.get("unenchanted_chance");
                if (un != null && un.isJsonPrimitive()) {
                    return clamp01(un.getAsDouble());
                }
                return 1.0;
            }
            if (type.contains("all_of")) {
                JsonArray terms = o.getAsJsonArray("terms");
                if (terms != null) {
                    double m = 1.0;
                    for (JsonElement e : terms) {
                        m *= conditionChance(e);
                    }
                    return m;
                }
            }
        } catch (Throwable ignored) {
        }
        return 1.0;
    }

    private static double clamp01(double v) {
        return v < 0 ? 0 : (v > 1 ? 1 : v);
    }

    private static int[] countRange(JsonObject entry) {
        for (JsonObject fn : modifiers(entry)) {
            String fnType = string(fn, "type");
            if (fnType == null || !fnType.contains("set_count")) {
                continue;
            }
            JsonElement count = fn.get("count");
            if (count == null) {
                continue;
            }
            if (count.isJsonPrimitive()) {
                int v = Math.max(0, count.getAsInt());
                return new int[]{v, v};
            }
            if (count.isJsonObject()) {
                JsonObject o = count.getAsJsonObject();
                if (o.has("value")) {
                    int v = o.get("value").getAsInt();
                    return new int[]{v, v};
                }
                int min = o.has("min") ? o.get("min").getAsInt() : 1;
                int max = o.has("max") ? o.get("max").getAsInt() : min;
                if (max < min) {
                    int t = min;
                    min = max;
                    max = t;
                }
                return new int[]{Math.max(0, min), Math.max(0, max)};
            }
        }
        return new int[]{1, 1};
    }

    /** Loot tables in 26.3 use "modifier"; older data uses "functions". */
    private static List<JsonObject> modifiers(JsonObject entry) {
        List<JsonObject> out = new ArrayList<>();
        for (String key : new String[]{"modifier", "functions"}) {
            JsonElement el = entry.get(key);
            if (el == null) {
                continue;
            }
            if (el.isJsonObject()) {
                out.add(el.getAsJsonObject());
            } else if (el.isJsonArray()) {
                for (JsonElement e : el.getAsJsonArray()) {
                    if (e.isJsonObject()) {
                        out.add(e.getAsJsonObject());
                    }
                }
            }
        }
        return out;
    }

    /** "（中毒 II，0:45）" for tipped arrows and potions, "" otherwise. */
    private static String potionSuffix(JsonObject entry) {
        for (JsonObject fn : modifiers(entry)) {
            String fnType = string(fn, "type");
            if (fnType == null || !fnType.contains("set_potion")) {
                continue;
            }
            String potionId = string(fn, "id");
            if (potionId == null) {
                continue;
            }
            try {
                var potion = BuiltInRegistries.POTION.get(ResourceLocation.parse(potionId));
                if (potion == null) {
                    return "";
                }
                List<String> parts = new ArrayList<>();
                for (var effect : potion.getEffects()) {
                    String name = effect.getEffect().value().getDisplayName().getString();
                    int amp = effect.getAmplifier();
                    String level = amp > 0 ? " " + roman(amp + 1) : "";
                    String time = mmss(effect.getDuration());
                    parts.add(net.minecraft.network.chat.Component
                            .translatable("mobtracker.effect.with_time", name + level, time).getString());
                }
                return parts.isEmpty() ? "" : net.minecraft.network.chat.Component
                        .translatable("mobtracker.effect.suffix", String.join(" / ", parts)).getString();
            } catch (Throwable t) {
                return "";
            }
        }
        return "";
    }

    private static String roman(int n) {
        return switch (n) {
            case 1 -> "I";
            case 2 -> "II";
            case 3 -> "III";
            case 4 -> "IV";
            case 5 -> "V";
            default -> String.valueOf(n);
        };
    }

    private static String mmss(int ticks) {
        int total = Math.max(0, ticks) / 20;
        return String.format("%d:%02d", total / 60, total % 60);
    }

    private static double weight(JsonObject entry) {
        JsonElement w = entry.get("weight");
        return w == null ? 1.0 : Math.max(0.0, w.getAsDouble());
    }

    private static double number(JsonElement el, double fallback) {
        if (el == null) {
            return fallback;
        }
        try {
            if (el.isJsonPrimitive()) {
                return el.getAsDouble();
            }
            if (el.isJsonObject()) {
                JsonObject o = el.getAsJsonObject();
                if (o.has("value")) {
                    return o.get("value").getAsDouble();
                }
                double min = o.has("min") ? o.get("min").getAsDouble() : fallback;
                double max = o.has("max") ? o.get("max").getAsDouble() : min;
                return (min + max) / 2.0;
            }
        } catch (Throwable ignored) {
        }
        return fallback;
    }

    private static String string(JsonObject o, String key) {
        JsonElement el = o.get(key);
        return el != null && el.isJsonPrimitive() ? el.getAsString() : null;
    }

    private static String idOf(JsonElement el) {
        if (el == null) {
            return null;
        }
        if (el.isJsonPrimitive()) {
            return el.getAsString();
        }
        if (el.isJsonObject()) {
            JsonObject o = el.getAsJsonObject();
            for (String k : new String[]{"id", "name", "item", "value"}) {
                JsonElement v = o.get(k);
                if (v != null && v.isJsonPrimitive()) {
                    return v.getAsString();
                }
            }
        }
        return null;
    }
}
