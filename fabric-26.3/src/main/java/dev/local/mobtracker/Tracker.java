package dev.local.mobtracker;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Holds the current tracking selection and does the entity scanning.
 * Client side only: it can only see entities the client already knows about
 * (about 8 chunks / 128 blocks in vanilla).
 */
public final class Tracker {
    private static final double RANGE = 128.0;
    /** Scans (100 ms each) a lost target is still shown as "last known" (about 2 s). */
    private static final int MAX_LOST_SCANS = 20;

    private static EntityType<?> selectedType;
    private static String selectedName;
    private static UUID currentId;
    private static Vec3 lastPos;
    private static long lastScan;
    private static int lostScans;

    private Tracker() {
    }

    public static synchronized String selectedName() {
        return selectedName;
    }

    /** Entity name in the player's language; falls back to the stored alias. */
    public static String entityName(EntityType<?> type, String fallback) {
        if (type != null) {
            String s = type.getDescription().getString();
            if (s != null && !s.isEmpty()) {
                return s;
            }
        }
        return fallback == null ? "" : fallback;
    }

    /** Name of the current target, in the player's language. */
    public static synchronized String displayName() {
        return entityName(selectedType, selectedName);
    }


    /** The tracked entity if it is still loaded, regardless of visibility. */
    public static synchronized Entity liveTarget() {
        return current();
    }

    public static synchronized Entity current() {
        Minecraft mc = Minecraft.getInstance();
        ClientLevel level = mc.level;
        if (level == null || currentId == null) {
            return null;
        }
        for (Entity e : level.entitiesForRendering()) {
            if (e.getUUID().equals(currentId) && e.isAlive() && !e.isRemoved()) {
                return e;
            }
        }
        return null;
    }

    public static synchronized Vec3 lastKnownPos() {
        Entity e = current();
        if (e != null) {
            return e.position();
        }
        return lostScans >= MAX_LOST_SCANS ? null : lastPos;
    }

    public static synchronized void clear() {
        selectedType = null;
        selectedName = null;
        currentId = null;
        lastPos = null;
        lostScans = 0;
    }

    public record TypeEntry(String name, EntityType<?> type, double distance) {
    }

    /** Nearby entity types matching the filter, nearest first. */
    public static synchronized List<TypeEntry> nearbyTypes(String filter) {
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer player = mc.player;
        ClientLevel level = mc.level;
        List<TypeEntry> out = new ArrayList<>();
        if (player == null || level == null) {
            return out;
        }
        String f = filter == null ? "" : filter.trim().toLowerCase();
        Map<String, EntityType<?>> types = new LinkedHashMap<>();
        Map<String, Double> nearest = new LinkedHashMap<>();
        for (Entity e : level.entitiesForRendering()) {
            if (e == player || e.getType().getCategory() == MobCategory.MISC) {
                continue;
            }
            double d = Math.sqrt(e.distanceToSqr(player));
            if (d > RANGE) {
                continue;
            }
            String name = e.getType().getDescription().getString();
            if (!f.isEmpty() && !Pinyin.matches(name, f)
                    && !net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE.getKey(e.getType())
                    .getPath().contains(f)) {
                continue;
            }
            types.putIfAbsent(name, e.getType());
            nearest.merge(name, d, Math::min);
        }
        for (Map.Entry<String, EntityType<?>> en : types.entrySet()) {
            out.add(new TypeEntry(en.getKey(), en.getValue(), nearest.get(en.getKey())));
        }
        out.sort(Comparator.comparingDouble(TypeEntry::distance));
        return out;
    }

    /** Selects a type by its display name (used by the search screen). */
    public static synchronized void select(String name) {
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer player = mc.player;
        ClientLevel level = mc.level;
        if (player == null || level == null) {
            return;
        }
        EntityType<?> type = null;
        for (Entity e : level.entitiesForRendering()) {
            if (e.getType().getDescription().getString().equals(name)) {
                type = e.getType();
                break;
            }
        }
        if (type == null) {
            return;
        }
        selectedType = type;
        selectedName = name;
        currentId = null;
        lastPos = null;
        lostScans = 0;
        Entity best = nearestOfType(level, player);
        if (best != null) {
            currentId = best.getUUID();
            lastPos = best.position();
        }
    }

    /** Cycles to the next nearby entity type, ordered by distance. */
    public static synchronized void cycle() {
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer player = mc.player;
        ClientLevel level = mc.level;
        if (player == null || level == null) {
            return;
        }

        Map<String, EntityType<?>> types = new LinkedHashMap<>();
        Map<String, Double> nearest = new LinkedHashMap<>();

        for (Entity e : level.entitiesForRendering()) {
            if (e == player) {
                continue;
            }
            if (e.getType().getCategory() == MobCategory.MISC) {
                continue;
            }
            double d = Math.sqrt(e.distanceToSqr(player));
            if (d > RANGE) {
                continue;
            }
            String name = e.getType().getDescription().getString();
            types.putIfAbsent(name, e.getType());
            nearest.merge(name, d, Math::min);
        }

        if (types.isEmpty()) {
            clear();
            return;
        }

        List<String> order = new ArrayList<>(types.keySet());
        order.sort(Comparator.comparingDouble(nearest::get));

        int idx = 0;
        if (selectedName != null) {
            int cur = order.indexOf(selectedName);
            if (cur >= 0) {
                idx = (cur + 1) % order.size();
            }
        }
        selectedName = order.get(idx);
        selectedType = types.get(selectedName);
        currentId = null;
        lastPos = null;
        lostScans = 0;

        Entity best = nearestOfType(level, player);
        if (best != null) {
            currentId = best.getUUID();
            lastPos = best.position();
        }
    }

    /**
     * Starts tracking the best mob that drops the given item (Ctrl + click in a container).
     * Returns a short feedback message, or null when the item is unknown.
     */
    public static synchronized String selectItemDrops(net.minecraft.world.item.ItemStack stack) {
        if (stack == null || stack.isEmpty()) {
            return null;
        }
        String itemId = net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(stack.getItem()).toString();
        List<Drops.Entry> entries = Drops.forItem(itemId);
        String itemName = stack.getHoverName().getString();
        if (entries.isEmpty()) {
            return Component.translatable("mobtracker.chat.no_drops", itemName).getString();
        }
        Drops.Entry best = entries.get(0);
        selectType(best.type(), best.typeName());
        return Component.translatable("mobtracker.chat.tracking", itemName, entityName(best.type(), best.typeName())).getString();
    }

    /** Selects a specific entity type (used by the item search screen). */
    public static synchronized void selectType(EntityType<?> type, String name) {
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer player = mc.player;
        ClientLevel level = mc.level;        if (player == null || level == null || type == null) {
            return;
        }
        selectedType = type;
        selectedName = name;
        currentId = null;
        lastPos = null;
        lostScans = 0;
        Entity best = nearestOfType(level, player);
        if (best != null) {
            currentId = best.getUUID();
            lastPos = best.position();
        }
    }

    private static Entity nearestOfType(ClientLevel level, LocalPlayer player) {
        Entity best = null;
        double bestD = Double.MAX_VALUE;
        Entity aimed = null;
        double bestAim = 0.94;   // cos(约 20°)
        for (Entity e : level.entitiesForRendering()) {
            if (e.getType() != selectedType || !e.isAlive() || e.isRemoved()) {
                continue;
            }
            double d = e.distanceToSqr(player);
            if (d > RANGE * RANGE) {
                continue;
            }
            if (d < bestD) {
                bestD = d;
                best = e;
            }
            // 准星附近的目标优先
            Vec3 look = player.getLookAngle();
            Vec3 to = e.position().add(0, e.getBbHeight() * 0.5, 0).subtract(player.getEyePosition()).normalize();
            double dot = look.dot(to);
            if (dot > bestAim) {
                bestAim = dot;
                aimed = e;
            }
        }
        return aimed != null ? aimed : best;
    }

    /** Called every client tick. */
    public static synchronized void tick() {
        if (selectedType == null) {
            return;
        }
        long now = System.currentTimeMillis();
        if (now - lastScan < 100) {
            return;
        }
        lastScan = now;

        Minecraft mc = Minecraft.getInstance();
        LocalPlayer player = mc.player;
        ClientLevel level = mc.level;
        if (player == null || level == null) {
            clear();
            return;
        }

        Entity cur = current();
        if (cur != null) {
            lastPos = cur.position();
            lostScans = 0;
            return;
        }
        Entity next = nearestOfType(level, player);
        if (next != null) {
            currentId = next.getUUID();
            lastPos = next.position();
            lostScans = 0;
            return;
        }
        if (lostScans < MAX_LOST_SCANS) {
            lostScans++;
        } else {
            // Target is gone: stop pointing at its old position.
            lastPos = null;
            currentId = null;
        }
    }

    /** Text shown on the HUD, or null when nothing is tracked. */
    public static synchronized String hudLine() {
        if (selectedName == null) {
            return null;
        }
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer player = mc.player;
        if (player == null) {
            return null;
        }
        Vec3 pos = lastKnownPos();
        if (pos == null) {
            return Component.translatable("mobtracker.hud.lost", displayName()).getString();
        }
        double dx = pos.x - player.getX();
        double dy = pos.y - player.getY();
        double dz = pos.z - player.getZ();
        double dist = Math.sqrt(dx * dx + dz * dz);
        String vertical = "";
        if (Math.abs(dy) >= 1.5) {
            vertical = Component.translatable(dy > 0 ? "mobtracker.hud.up" : "mobtracker.hud.down",
                    String.format("%.0f", Math.abs(dy))).getString();
        }
        String prefix = Component.translatable(current() != null
                ? "mobtracker.hud.tracking" : "mobtracker.hud.last_known").getString();
        return Component.translatable("mobtracker.hud.line", prefix, displayName(),
                String.format("%.0f", dist), vertical).getString();
    }

    /** 0..7, 0 = straight ahead, increasing clockwise (right); -1 = no target. */
    public static synchronized int direction8() {
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer player = mc.player;
        if (player == null) {
            return -1;
        }
        Vec3 pos = lastKnownPos();
        if (pos == null) {
            return -1;
        }
        double dx = pos.x - player.getX();
        double dz = pos.z - player.getZ();
        if (dx * dx + dz * dz < 1.0) {
            return 0;
        }
        double targetYaw = Math.toDegrees(Math.atan2(-dx, dz));
        double rel = wrapDegrees(targetYaw - player.getYRot());
        int idx = (int) Math.round(rel / 45.0);
        return Math.floorMod(idx, 8);
    }

    /** Continuous angle to the target in radians (0 = up, clockwise); NaN when unknown. */
    public static synchronized double angleRadians() {
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer player = mc.player;
        if (player == null) {
            return Double.NaN;
        }
        Vec3 pos = lastKnownPos();
        if (pos == null) {
            return Double.NaN;
        }
        double dx = pos.x - player.getX();
        double dz = pos.z - player.getZ();
        if (dx * dx + dz * dz < 1.0) {
            return 0.0;
        }
        double targetYaw = Math.toDegrees(Math.atan2(-dx, dz));
        double rel = wrapDegrees(targetYaw - player.getYRot());
        return Math.toRadians(rel);
    }

    private static double wrapDegrees(double deg) {
        double d = deg % 360.0;
        if (d >= 180.0) {
            d -= 360.0;
        }
        if (d < -180.0) {
            d += 360.0;
        }
        return d;
    }
}
