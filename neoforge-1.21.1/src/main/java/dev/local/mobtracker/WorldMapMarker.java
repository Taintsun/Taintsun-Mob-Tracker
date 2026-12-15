package dev.local.mobtracker;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.world.phys.Vec3;

import java.lang.reflect.Field;

/**
 * Draws the tracked target on Xaero's world map screen. No mixin: Fabric's screen
 * events let us render after the screen. The map's pixels-per-block factor is
 * calibrated from the block under the cursor so panning and zooming stay consistent.
 */
public final class WorldMapMarker {
    private static final String GUI_MAP_CLASS = "xaero.map.gui.GuiMap";
    private static final double RADIUS = 5.0;
    private static final double MIN_RADIUS = 2.5;

    private static Field cameraX;
    private static Field cameraZ;
    private static Field scale;
    private static Field screenScale;
    private static Field mouseBlockPosX;
    private static Field mouseBlockPosZ;
    private static boolean fieldsResolved;
    private static double lastRatio = Double.NaN;
    private static double ratioScaleRef = Double.NaN;

    private WorldMapMarker() {
    }

    public static boolean isWorldMap(Screen screen) {
        return screen != null && screen.getClass().getName().equals(GUI_MAP_CLASS);
    }

    /** Registers the world map overlay for every screen that gets opened. */
    public static void register() {
        // NeoForge：监听界面初始化 + 渲染后事件（由入口在构造时调用一次）
        net.neoforged.neoforge.common.NeoForge.EVENT_BUS.addListener(
                (net.neoforged.neoforge.client.event.ScreenEvent.Init.Post event) -> {
                    if (isWorldMap(event.getScreen())) {
                        net.neoforged.neoforge.common.NeoForge.EVENT_BUS.addListener(
                                (net.neoforged.neoforge.client.event.ScreenEvent.Render.Post render) -> {
                                    if (isWorldMap(render.getScreen())) {
                                        draw(render.getGuiGraphics(), render.getScreen(),
                                                render.getMouseX(), render.getMouseY());
                                    }
                                });
                    }
                });
    }

    private static boolean resolveFields(Screen screen) {
        if (fieldsResolved) {
            return cameraX != null;
        }
        fieldsResolved = true;
        try {
            Class<?> type = screen.getClass();
            cameraX = type.getDeclaredField("cameraX");
            cameraZ = type.getDeclaredField("cameraZ");
            scale = type.getDeclaredField("scale");
            screenScale = type.getDeclaredField("screenScale");
            mouseBlockPosX = type.getDeclaredField("mouseBlockPosX");
            mouseBlockPosZ = type.getDeclaredField("mouseBlockPosZ");
            cameraX.setAccessible(true);
            cameraZ.setAccessible(true);
            scale.setAccessible(true);
            screenScale.setAccessible(true);
            mouseBlockPosX.setAccessible(true);
            mouseBlockPosZ.setAccessible(true);
        } catch (Throwable t) {
            cameraX = null;
            System.out.println("[mobtracker] world map fields unavailable: " + t);
        }
        return cameraX != null;
    }

    private static double read(Field f, Object target, double fallback) {
        if (f == null) {
            return fallback;
        }
        try {
            return f.getDouble(target);
        } catch (Throwable t) {
            return fallback;
        }
    }

    private static int readInt(Field f, Object target, int fallback) {
        if (f == null) {
            return fallback;
        }
        try {
            return f.getInt(target);
        } catch (Throwable t) {
            return fallback;
        }
    }

    public static void draw(GuiGraphics g, Screen screen, int mouseX, int mouseY) {
        if (!isWorldMap(screen) || !resolveFields(screen)) {
            return;
        }
        Vec3 pos = Tracker.lastKnownPos();
        if (pos == null) {
            return;
        }

        double cx = read(cameraX, screen, Double.NaN);
        double cz = read(cameraZ, screen, Double.NaN);
        double scaleValue = read(scale, screen, 0.0);
        double guiScale = read(screenScale, screen, 1.0);
        if (Double.isNaN(cx) || Double.isNaN(cz)) {
            return;
        }

        int mbx = readInt(mouseBlockPosX, screen, 0);
        int mbz = readInt(mouseBlockPosZ, screen, 0);
        double halfW = screen.width / 2.0;
        double halfH = screen.height / 2.0;

        if (!Double.isNaN(lastRatio) && Math.abs(scaleValue - ratioScaleRef) > Math.abs(ratioScaleRef) * 0.02) {
            lastRatio = Double.NaN;
        }

        double sample = Double.NaN;
        double dBlkX = mbx - cx;
        double dBlkZ = mbz - cz;
        double dPixX = mouseX - halfW;
        double dPixZ = mouseY - halfH;
        if (Math.abs(dBlkX) > 8 && Math.abs(dBlkX) < 2000) {
            sample = dPixX / dBlkX;
        }
        if (Math.abs(dBlkZ) > 8 && Math.abs(dBlkZ) < 2000) {
            double ratioZ = dPixZ / dBlkZ;
            sample = Double.isNaN(sample) ? ratioZ : (sample + ratioZ) / 2.0;
        }

        double pxPerBlock;
        if (Double.isNaN(sample) || !(Math.abs(sample) > 0.00001)) {
            pxPerBlock = Double.isNaN(lastRatio)
                    ? (scaleValue > 0 ? scaleValue / Math.max(1.0, guiScale) : 0)
                    : lastRatio;
        } else {
            if (Double.isNaN(lastRatio)) {
                lastRatio = sample;
                ratioScaleRef = scaleValue;
            }
            pxPerBlock = lastRatio;
        }
        if (!(pxPerBlock > 0.00001)) {
            return;
        }

        double sx = halfW + (pos.x - cx) * pxPerBlock;
        double sy = halfH + (pos.z - cz) * pxPerBlock;

        // No smoothing: the map does not interpolate either, so this only lags.
        sx = Math.round(sx);
        sy = Math.round(sy);

        double margin = 6.0;
        double radius = RADIUS;
        if (sx < margin || sx > screen.width - margin || sy < margin || sy > screen.height - margin) {
            sx = Math.max(margin, Math.min(screen.width - margin, sx));
            sy = Math.max(margin, Math.min(screen.height - margin, sy));
            radius = MIN_RADIUS;
        }

        if (MarkerAssets.active(MarkerAssets.SCOPE_MAP)) {
            MinimapMarker.drawImage(g, sx, sy);
        } else {
            MinimapMarker.drawDot(g, sx, sy, radius);
        }
    }
}
