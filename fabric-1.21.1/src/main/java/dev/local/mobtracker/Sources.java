package dev.local.mobtracker;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.fabricmc.loader.api.FabricLoader;
import net.fabricmc.loader.api.ModContainer;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Stream;

/**
 * Non-kill item sources: shearing, milking, sniffing, brushing, structure loot.
 * Sources that point at a living mob are trackable; block/structure sources are not.
 * Descriptions are translation keys resolved in the player's language.
 */
public final class Sources {
    /** translation key + args + optional entity id (null = not a mob). */
    private record Source(String key, Object[] args, String entityId) {
    }

    private static final Map<String, List<Source>> BY_ITEM = new LinkedHashMap<>();
    private static boolean built;

    /** Archaeology site id -> translation key. */
    private static final Map<String, String> SITE_KEYS = Map.of(
            "desert_pyramid", "mobtracker.site.desert_pyramid",
            "desert_well", "mobtracker.site.desert_well",
            "ocean_ruin_cold", "mobtracker.site.ocean_ruin_cold",
            "ocean_ruin_warm", "mobtracker.site.ocean_ruin_warm",
            "trail_ruins_common", "mobtracker.site.trail_ruins",
            "trail_ruins_rare", "mobtracker.site.trail_ruins_rare"
    );

    private static String tr(String key, Object... args) {
        return Component.translatable(key, args).getString();
    }

    private static void add(String itemId, String key, String entityId) {
        BY_ITEM.computeIfAbsent(itemId, k -> new ArrayList<>())
                .add(new Source(key, new Object[0], entityId));
    }

    private static void add(String itemId, String key, Object[] args, String entityId) {
        BY_ITEM.computeIfAbsent(itemId, k -> new ArrayList<>())
                .add(new Source(key, args, entityId));
    }

    static {
        add("minecraft:egg", "mobtracker.source.egg", "minecraft:chicken");
        add("minecraft:brown_egg", "mobtracker.source.egg.brown", "minecraft:chicken");
        add("minecraft:blue_egg", "mobtracker.source.egg.blue", "minecraft:chicken");
        add("minecraft:milk_bucket", "mobtracker.source.milk", "minecraft:cow");
        add("minecraft:honey_bottle", "mobtracker.source.honey_bottle", "minecraft:bee");
        add("minecraft:honeycomb", "mobtracker.source.honeycomb", "minecraft:bee");
        add("minecraft:goat_horn", "mobtracker.source.goat_horn", "minecraft:goat");
        add("minecraft:torchflower_seeds", "mobtracker.source.sniffer_seeds", "minecraft:sniffer");
        add("minecraft:pitcher_pod", "mobtracker.source.sniffer_seeds", "minecraft:sniffer");
        add("minecraft:turtle_egg", "mobtracker.source.turtle_egg", "minecraft:turtle");
        add("minecraft:armadillo_scute", "mobtracker.source.armadillo_scute", "minecraft:armadillo");
        add("minecraft:wolf_armor", "mobtracker.source.wolf_armor", "minecraft:armadillo");
        add("minecraft:white_wool", "mobtracker.source.wool", "minecraft:sheep");
        add("minecraft:sniffer_egg", "mobtracker.source.sniffer_egg", (String) null);
        add("minecraft:dragon_egg", "mobtracker.source.dragon_egg", (String) null);
        add("minecraft:elytra", "mobtracker.source.elytra", (String) null);
        add("minecraft:echo_shard", "mobtracker.source.ancient_city", (String) null);
        add("minecraft:disc_fragment_5", "mobtracker.source.ancient_city", (String) null);
        add("minecraft:music_disc_pigstep", "mobtracker.source.bastion", (String) null);
        add("minecraft:netherite_scrap", "mobtracker.source.netherite_scrap", (String) null);
        add("minecraft:heavy_core", "mobtracker.source.heavy_core", (String) null);
        add("minecraft:mace", "mobtracker.source.mace", (String) null);
    }

    private Sources() {
    }

    public static synchronized void ensureBuilt() {
        if (built) {
            return;
        }
        built = true;
        try {
            scanArchaeology();
        } catch (Throwable t) {
            System.out.println("[mobtracker] archaeology scan failed: " + t);
        }
    }

    private static void scanArchaeology() {
        for (ModContainer mod : FabricLoader.getInstance().getAllMods()) {
            Optional<Path> dataOpt = mod.findPath("data");
            if (dataOpt.isEmpty()) {
                continue;
            }
            List<Path> files;
            try (Stream<Path> stream = Files.walk(dataOpt.get())) {
                files = stream.filter(Files::isRegularFile)
                        .filter(p -> {
                            String s = p.toString().replace('\\', '/');
                            return s.contains("/loot_table/archaeology/") && s.endsWith(".json");
                        })
                        .toList();
            } catch (Throwable t) {
                continue;
            }
            for (Path path : files) {
                String normalized = path.toString().replace('\\', '/');
                int idx = normalized.indexOf("/loot_table/archaeology/");
                if (idx < 0) {
                    continue;
                }
                String tail = normalized.substring(idx + "/loot_table/archaeology/".length());
                String site = tail.substring(0, tail.length() - ".json".length());
                String siteKey = SITE_KEYS.get(site);
                String siteName = siteKey == null ? site : tr(siteKey);
                try (InputStream in = Files.newInputStream(path)) {
                    JsonObject root = JsonParser.parseReader(
                            new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject();
                    JsonArray pools = root.getAsJsonArray("pools");
                    if (pools == null) {
                        continue;
                    }
                    for (JsonElement poolEl : pools) {
                        if (!poolEl.isJsonObject()) {
                            continue;
                        }
                        JsonArray entries = poolEl.getAsJsonObject().getAsJsonArray("entries");
                        if (entries == null) {
                            continue;
                        }
                        double total = 0;
                        for (JsonElement el : entries) {
                            if (el.isJsonObject()) {
                                JsonElement w = el.getAsJsonObject().get("weight");
                                total += w == null ? 1.0 : Math.max(0.0, w.getAsDouble());
                            }
                        }
                        if (total <= 0) {
                            continue;
                        }
                        for (JsonElement el : entries) {
                            if (!el.isJsonObject()) {
                                continue;
                            }
                            JsonObject entry = el.getAsJsonObject();
                            String type = entry.has("type") ? entry.get("type").getAsString() : "";
                            if (!type.contains("item")) {
                                continue;
                            }
                            JsonElement nameEl = entry.get("name");
                            if (nameEl == null || !nameEl.isJsonPrimitive()) {
                                continue;
                            }
                            String itemId = nameEl.getAsString();
                            double weight = entry.has("weight") ? entry.get("weight").getAsDouble() : 1.0;
                            double chance = weight / total * 100.0;
                            add(itemId, "mobtracker.source.archaeology",
                                    new Object[]{siteName, String.format("%.0f", chance)}, null);
                        }
                    }
                } catch (Throwable ignored) {
                    // skip broken table
                }
            }
        }
        System.out.println("[mobtracker] sources: " + BY_ITEM.size() + " items");
    }

    public record Hit(String itemName, String itemId, String description, EntityType<?> mob) {
    }

    private static EntityType<?> resolveMob(String entityId) {
        if (entityId == null) {
            return null;
        }
        try {
            ResourceLocation id = ResourceLocation.tryParse(entityId);
            if (id == null) {
                return null;
            }
            Optional<? extends EntityType<?>> opt = BuiltInRegistries.ENTITY_TYPE.getOptional(id);
            return opt.orElse(null);
        } catch (Throwable t) {
            return null;
        }
    }

    /** All known non-kill sources whose item matches the search text. */
    public static synchronized List<Hit> search(String filter) {
        ensureBuilt();
        String f = filter == null ? "" : filter.trim().toLowerCase();
        List<Hit> out = new ArrayList<>();
        if (f.isEmpty()) {
            return out;
        }
        for (Item item : BuiltInRegistries.ITEM) {
            String itemId = BuiltInRegistries.ITEM.getKey(item).toString();
            List<Source> sources = BY_ITEM.get(itemId);
            if (sources == null || sources.isEmpty()) {
                continue;
            }
            String name;
            try {
                name = new ItemStack(item).getHoverName().getString();
            } catch (Throwable t) {
                continue;
            }
            if (!Pinyin.matches(name, f) && !itemId.contains(f)) {
                continue;
            }
            for (Source source : sources) {
                out.add(new Hit(name, itemId, tr(source.key(), source.args()), resolveMob(source.entityId())));
            }
            if (out.size() >= 40) {
                break;
            }
        }
        return out;
    }
}
