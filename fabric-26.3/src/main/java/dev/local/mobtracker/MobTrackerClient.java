package dev.local.mobtracker;

import com.mojang.blaze3d.platform.InputConstants;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.resources.Identifier;
import net.minecraft.world.phys.Vec3;

/**
 * Client-only mob tracker: opens a search screen, points at the nearest entity of the
 * chosen type, and marks it on Xaero's minimap when that mod is installed.
 */
public final class MobTrackerClient implements ClientModInitializer {
    private static final String MOD_ID = "mobtracker";

    private static KeyMapping openKey;
    private static KeyMapping clearKey;
    private static KeyMapping pickKey;
    private static KeyMapping.Category category;

    @Override
    public void onInitializeClient() {
        category = KeyMapping.Category.register(Identifier.fromNamespaceAndPath(MOD_ID, "main"));

        openKey = KeyMappingHelper.registerKeyMapping(
                new KeyMapping("key.mobtracker.search", InputConstants.KEY_T, category));
        clearKey = KeyMappingHelper.registerKeyMapping(
                new KeyMapping("key.mobtracker.stop", InputConstants.KEY_Y, category));
        pickKey = KeyMappingHelper.registerKeyMapping(
                new KeyMapping("key.mobtracker.pick", InputConstants.KEY_LALT, category));

        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            while (openKey.consumeClick()) {
                client.setScreenAndShow(new TrackerScreen());
            }
            while (clearKey.consumeClick()) {
                Tracker.clear();
            }
            Tracker.tick();
        });

        HudElementRegistry.addLast(Identifier.fromNamespaceAndPath(MOD_ID, "hud"),
                (extractor, delta) -> renderHud(extractor));

        ScreenEvents.AFTER_INIT.register((client, screen, scaledWidth, scaledHeight) -> {
            if (WorldMapMarker.isWorldMap(screen)) {
                ScreenEvents.afterExtract(screen).register(
                        (s, graphics, mouseX, mouseY, tickDelta) -> WorldMapMarker.draw(graphics, s, mouseX, mouseY));
            }
        });

        ContainerTrack.register();
    }

    /** Key that must be held while left clicking an item in a container. */
    public static KeyMapping pickKey() {
        return pickKey;
    }

    private static void renderHud(GuiGraphicsExtractor g) {
        Minecraft mc = Minecraft.getInstance();
        String line = Tracker.hudLine();
        if (line == null) {
            return;
        }
        Font font = mc.font;
        int center = g.guiWidth() / 2;
        g.text(font, line, center - font.width(line) / 2, 32, 0xFFFFFFFF);

        double angle = Tracker.angleRadians();
        if (!Double.isNaN(angle)) {
            drawArrow(g, center, 58, angle);
        }
    }

    /** Draws the target on Xaero's minimap: inside the map, or clamped to its edge. */
    private static void drawXaeroMarker(GuiGraphicsExtractor g, LocalPlayer player, Vec3 pos) {
        if (!XaeroBridge.isPresent()) {
            return;
        }
        int[] rect = XaeroBridge.rect(g.guiWidth());
        if (rect == null) {
            return;
        }
        int rx = rect[0];
        int ry = rect[1];
        int rw = rect[2];
        int rh = rect[3];
        if (rw <= 4 || rh <= 4) {
            return;
        }

        double zoom = XaeroBridge.zoom();
        double dx = pos.x - player.getX();
        double dz = pos.z - player.getZ();

        double px = dx / zoom;
        double py = dz / zoom;
        double cx = rx + rw / 2.0;
        double cy = ry + rh / 2.0;
        double radius = Math.min(rw, rh) / 2.0 - 3.0;

        double len = Math.hypot(px, py);
        double x;
        double y;
        boolean onEdge = len > radius;
        if (onEdge && len > 0) {
            x = cx + px / len * radius;
            y = cy + py / len * radius;
        } else {
            x = cx + px;
            y = cy + py;
        }

        int ix = (int) Math.round(x);
        int iy = (int) Math.round(y);
        g.fill(ix - 2, iy - 2, ix + 3, iy + 3, 0xFF101010);
        g.fill(ix - 1, iy - 1, ix + 2, iy + 2, onEdge ? 0xFFFF4040 : 0xFFFFD040);
    }

    /** Draws a triangle pointing along {@code angle} (0 = up, clockwise, radians). */
    private static void drawArrow(GuiGraphicsExtractor g, int cx, int cy, double angle) {
        double dx = Math.sin(angle);
        double dy = -Math.cos(angle);
        double px = -dy;
        double py = dx;

        double tipX = cx + dx * 11;
        double tipY = cy + dy * 11;
        double baseX = cx - dx * 5;
        double baseY = cy - dy * 5;
        double half = 6.0;

        // dark outline, slightly bigger
        triangle(g,
                tipX + dx * 1.6, tipY + dy * 1.6,
                baseX - dx * 1.6 + px * (half + 1.4), baseY - dy * 1.6 + py * (half + 1.4),
                baseX - dx * 1.6 - px * (half + 1.4), baseY - dy * 1.6 - py * (half + 1.4),
                0xB0000000);
        triangle(g,
                tipX, tipY,
                baseX + px * half, baseY + py * half,
                baseX - px * half, baseY - py * half,
                0xFFFFC93C);
    }

    private static void triangle(GuiGraphicsExtractor g,
                                 double x1, double y1,
                                 double x2, double y2,
                                 double x3, double y3,
                                 int color) {
        int minY = (int) Math.floor(Math.min(y1, Math.min(y2, y3)));
        int maxY = (int) Math.ceil(Math.max(y1, Math.max(y2, y3)));
        double[] xs = new double[3];
        for (int y = minY; y <= maxY; y++) {
            double yy = y + 0.5;
            int n = 0;
            n = edge(x1, y1, x2, y2, yy, xs, n);
            n = edge(x2, y2, x3, y3, yy, xs, n);
            n = edge(x3, y3, x1, y1, yy, xs, n);
            if (n < 2) {
                continue;
            }
            double left = Math.min(xs[0], xs[1]);
            double right = Math.max(xs[0], xs[1]);
            int x0 = (int) Math.round(left);
            int x1i = (int) Math.round(right);
            if (x1i > x0) {
                g.fill(x0, y, x1i, y + 1, color);
            }
        }
    }

    private static int edge(double ax, double ay, double bx, double by, double y, double[] out, int n) {
        if ((ay <= y && by > y) || (by <= y && ay > y)) {
            double t = (y - ay) / (by - ay);
            out[n++] = ax + t * (bx - ax);
        }
        return n;
    }
}
