package dev.local.mobtracker;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.server.packs.resources.ResourceManager;

import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Loader-specific access to loot tables (NeoForge).
 *
 * <p>The client resource manager only carries assets, so in singleplayer the loot
 * tables live in the integrated server's resource manager. Both are tried before
 * giving up, so the scan works whether or not a world is open.</p>
 */
public final class Platform {
    private static String lastSource = "none";

    private Platform() {
    }

    public static String lastSource() {
        return lastSource;
    }

    /** Every {@code data/<ns>/loot_table/...json}, keyed by table id (e.g. {@code minecraft:entities/zombie}). */
    public static Map<String, JsonObject> lootTables() {
        Minecraft mc = Minecraft.getInstance();
        if (mc != null) {
            Map<String, JsonObject> client = scan(mc.getResourceManager());
            if (!client.isEmpty()) {
                lastSource = "client";
                return client;
            }
            try {
                var server = mc.getSingleplayerServer();
                if (server != null) {
                    Map<String, JsonObject> serverTables = scan(server.getResourceManager());
                    if (!serverTables.isEmpty()) {
                        lastSource = "integrated-server";
                        return serverTables;
                    }
                }
            } catch (Throwable ignored) {
                // fall through
            }
        }
        lastSource = "none";
        return new LinkedHashMap<>();
    }

    private static Map<String, JsonObject> scan(ResourceManager rm) {
        Map<String, JsonObject> out = new LinkedHashMap<>();
        if (rm == null) {
            return out;
        }
        try {
            Map<ResourceLocation, Resource> found = rm.listResources(
                    "loot_table", path -> path.getPath().endsWith(".json"));
            for (var entry : found.entrySet()) {
                ResourceLocation key = entry.getKey();
                String namespace = key.getNamespace();
                String path = key.getPath();
                if (path.startsWith("data/")) {
                    path = path.substring("data/".length());
                }
                int idx = path.indexOf("loot_table/");
                String tablePath;
                if (idx >= 0) {
                    if (idx > 0) {
                        namespace = path.substring(0, idx - 1);
                    }
                    tablePath = path.substring(idx + "loot_table/".length());
                } else {
                    tablePath = path;
                }
                if (!tablePath.endsWith(".json")) {
                    continue;
                }
                tablePath = tablePath.substring(0, tablePath.length() - ".json".length());
                try (var in = entry.getValue().open()) {
                    JsonObject json = JsonParser.parseReader(
                            new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject();
                    out.put(namespace + ":" + tablePath, json);
                } catch (Throwable ignored) {
                    // skip broken json
                }
            }
        } catch (Throwable t) {
        }
        return out;
    }
}
