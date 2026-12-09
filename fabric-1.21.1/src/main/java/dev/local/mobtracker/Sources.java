package dev.local.mobtracker;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.fabricmc.loader.api.FabricLoader;
import net.fabricmc.loader.api.ModContainer;
import net.minecraft.core.registries.BuiltInRegistries;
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
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Stream;

/**
 * Non-kill item sources: shearing, milking, sniffing, brushing, structure loot.
 * Sources that point at a living mob are trackable; block/structure sources are not.
 */
public final class Sources {
    /** description + optional entity id (null = not a mob). */
    private record Source(String description, String entityId) {
    }

    private static final Map<String, List<Source>> BY_ITEM = new LinkedHashMap<>();
    private static boolean built;

    private static final Map<String, String> SITE_NAMES = Map.of(
            "desert_pyramid", "沙漠神殿",
            "desert_well", "沙漠水井",
            "ocean_ruin_cold", "寒带海底废墟",
            "ocean_ruin_warm", "暖水海底废墟",
            "trail_ruins_common", "古迹废墟",
            "trail_ruins_rare", "古迹废墟（稀有）"
    );

    private static void add(String itemId, String description, String entityId) {
        BY_ITEM.computeIfAbsent(itemId, k -> new ArrayList<>()).add(new Source(description, entityId));
    }

    static {
        add("minecraft:egg", "鸡会定期下蛋", "minecraft:chicken");
        add("minecraft:brown_egg", "鸡会定期下蛋（棕色鸡）", "minecraft:chicken");
        add("minecraft:blue_egg", "鸡会定期下蛋（蓝色鸡）", "minecraft:chicken");
        add("minecraft:milk_bucket", "用桶对牛挤奶", "minecraft:cow");
        add("minecraft:honey_bottle", "用玻璃瓶对蜂巢或蜂箱取蜜", "minecraft:bee");
        add("minecraft:honeycomb", "用剪刀剪蜂巢（蜂巢保留）", "minecraft:bee");
        add("minecraft:goat_horn", "山羊撞击方块时掉落", "minecraft:goat");
        add("minecraft:torchflower_seeds", "嗅探兽挖掘获得", "minecraft:sniffer");
        add("minecraft:pitcher_pod", "嗅探兽挖掘获得", "minecraft:sniffer");
        add("minecraft:turtle_egg", "海龟在沙滩上产卵", "minecraft:turtle");
        add("minecraft:armadillo_scute", "用刷子给犰狳刷毛", "minecraft:armadillo");
        add("minecraft:wolf_armor", "用犰狳鳞甲合成（需要犰狳）", "minecraft:armadillo");
        add("minecraft:white_wool", "用剪刀剪羊毛", "minecraft:sheep");
        add("minecraft:sniffer_egg", "刷暖水海底废墟的可疑的沙子", null);
        add("minecraft:dragon_egg", "击杀末影龙后在返回传送门生成", null);
        add("minecraft:elytra", "末地船里的物品展示框", null);
        add("minecraft:echo_shard", "远古城市战利品箱", null);
        add("minecraft:disc_fragment_5", "远古城市战利品箱", null);
        add("minecraft:music_disc_pigstep", "堡垒遗迹战利品箱", null);
        add("minecraft:netherite_scrap", "烧炼远古残骸", null);
        add("minecraft:heavy_core", "试炼密室的宝库", null);
        add("minecraft:mace", "用重型核心与旋风棒合成", null);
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
                String siteName = SITE_NAMES.getOrDefault(site, site);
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
                            add(itemId, String.format("刷可疑的方块（%s，约 %.0f%%）", siteName, chance), null);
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
                out.add(new Hit(name, itemId, source.description(), resolveMob(source.entityId())));
            }
            if (out.size() >= 40) {
                break;
            }
        }
        return out;
    }
}
