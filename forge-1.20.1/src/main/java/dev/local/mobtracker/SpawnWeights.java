package dev.local.mobtracker;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.entity.EntityType;

import java.util.Map;

/**
 * Rough "how often do you actually meet this mob" weights. Used to rank drops so a
 * common zombie beats a zombie horse that almost never spawns.
 */
public final class SpawnWeights {
    private static final double DEFAULT = 0.5;

    private static final Map<String, Double> WEIGHTS = Map.ofEntries(
            Map.entry("zombie", 1.0),
            Map.entry("skeleton", 1.0),
            Map.entry("creeper", 1.0),
            Map.entry("spider", 1.0),
            Map.entry("slime", 0.6),
            Map.entry("cow", 1.0),
            Map.entry("pig", 1.0),
            Map.entry("sheep", 1.0),
            Map.entry("chicken", 1.0),
            Map.entry("rabbit", 0.8),
            Map.entry("squid", 0.8),
            Map.entry("glow_squid", 0.3),
            Map.entry("cod", 0.6),
            Map.entry("salmon", 0.6),
            Map.entry("bat", 0.6),
            Map.entry("enderman", 0.35),
            Map.entry("witch", 0.15),
            Map.entry("husk", 0.35),
            Map.entry("drowned", 0.35),
            Map.entry("stray", 0.25),
            Map.entry("bogged", 0.25),
            Map.entry("zombie_villager", 0.05),
            Map.entry("zombified_piglin", 0.6),
            Map.entry("piglin", 0.5),
            Map.entry("hoglin", 0.2),
            Map.entry("zoglin", 0.05),
            Map.entry("blaze", 0.3),
            Map.entry("magma_cube", 0.3),
            Map.entry("ghast", 0.2),
            Map.entry("wither_skeleton", 0.15),
            Map.entry("guardian", 0.2),
            Map.entry("elder_guardian", 0.005),
            Map.entry("shulker", 0.05),
            Map.entry("phantom", 0.2),
            Map.entry("vex", 0.1),
            Map.entry("evoker", 0.02),
            Map.entry("vindicator", 0.05),
            Map.entry("pillager", 0.1),
            Map.entry("ravager", 0.02),
            Map.entry("illusioner", 0.001),
            Map.entry("warden", 0.001),
            Map.entry("wither", 0.001),
            Map.entry("ender_dragon", 0.001),
            Map.entry("zombie_horse", 0.001),
            Map.entry("skeleton_horse", 0.01),
            Map.entry("trader_llama", 0.01),
            Map.entry("wandering_trader", 0.02),
            Map.entry("allay", 0.02),
            Map.entry("axolotl", 0.03),
            Map.entry("goat", 0.1),
            Map.entry("frog", 0.1),
            Map.entry("tadpole", 0.1),
            Map.entry("bee", 0.3),
            Map.entry("panda", 0.05),
            Map.entry("polar_bear", 0.03),
            Map.entry("turtle", 0.05),
            Map.entry("dolphin", 0.05),
            Map.entry("pufferfish", 0.05),
            Map.entry("tropical_fish", 0.1),
            Map.entry("mooshroom", 0.02),
            Map.entry("llama", 0.1),
            Map.entry("horse", 0.15),
            Map.entry("donkey", 0.05),
            Map.entry("mule", 0.01),
            Map.entry("wolf", 0.1),
            Map.entry("cat", 0.1),
            Map.entry("ocelot", 0.02),
            Map.entry("parrot", 0.05),
            Map.entry("fox", 0.05),
            Map.entry("strider", 0.2),
            Map.entry("sniffer", 0.01),
            Map.entry("breeze", 0.05)
    );

    private SpawnWeights() {
    }

    public static double of(EntityType<?> type) {
        if (type == null) {
            return DEFAULT;
        }
        String path = BuiltInRegistries.ENTITY_TYPE.getKey(type).getPath();
        Double weight = WEIGHTS.get(path);
        if (weight != null) {
            return weight;
        }
        // Modded mobs: unknown, treat as uncommon rather than common.
        return path.contains("zombie") || path.contains("skeleton") ? 0.3 : DEFAULT;
    }
}
