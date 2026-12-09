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
 * Forge 1.20.1 loot table access. The client resource manager only has assets, so the
 * integrated server's manager is tried first; the folder is {@code loot_tables} here
 * (singular only from 1.21 on).
 */
public final class Platform {
    private Platform() {
    }

    public static Map<String, JsonObject> lootTables() {
        Minecraft mc = Minecraft.getInstance();
        if (mc == null) {
            return new LinkedHashMap<>();
        }
        try {
            var server = mc.getSingleplayerServer();
            if (server != null) {
                Map<String, JsonObject> serverTables = scan(server.getResourceManager());
                if (!serverTables.isEmpty()) {
                    return serverTables;
                }
            }
        } catch (Throwable ignored) {
            // fall through to client manager
        }
        return scan(mc.getResourceManager());
    }

    private static Map<String, JsonObject> scan(ResourceManager rm) {
        Map<String, JsonObject> out = new LinkedHashMap<>();
        if (rm == null) {
            return out;
        }
        try {
            Map<ResourceLocation, Resource> found = rm.listResources(
                    "loot_tables", path -> path.getPath().endsWith(".json"));
            for (var entry : found.entrySet()) {
                ResourceLocation key = entry.getKey();
                String namespace = key.getNamespace();
                String path = key.getPath();
                if (path.startsWith("data/")) {
                    path = path.substring("data/".length());
                }
                int idx = path.indexOf("loot_tables/");
                String tablePath;
                if (idx >= 0) {
                    if (idx > 0) {
                        namespace = path.substring(0, idx - 1);
                    }
                    tablePath = path.substring(idx + "loot_tables/".length());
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
        } catch (Throwable ignored) {
            // ignore
        }
        return out;
    }
}
