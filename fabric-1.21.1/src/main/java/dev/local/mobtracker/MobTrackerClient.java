package dev.local.mobtracker;

import com.mojang.blaze3d.platform.InputConstants;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.fabricmc.fabric.api.client.rendering.v1.HudRenderCallback;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;

/**
 * Client entry point for Minecraft 1.21.1 / Fabric.
 * Search screen, HUD arrow and tracking state; the Xaero integration is ported separately.
 */
public final class MobTrackerClient implements ClientModInitializer {
    public static final String MOD_ID = "mobtracker";
    private static final String CATEGORY = "key.categories.mobtracker";

    private static KeyMapping openKey;
    private static KeyMapping clearKey;
    private static KeyMapping pickKey;

    @Override
    public void onInitializeClient() {
        openKey = KeyBindingHelper.registerKeyBinding(
                new KeyMapping("key.mobtracker.search", InputConstants.KEY_T, CATEGORY));
        clearKey = KeyBindingHelper.registerKeyBinding(
                new KeyMapping("key.mobtracker.stop", InputConstants.KEY_Y, CATEGORY));
        pickKey = KeyBindingHelper.registerKeyBinding(
                new KeyMapping("key.mobtracker.pick", InputConstants.KEY_LALT, CATEGORY));

        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            while (openKey.consumeClick()) {
                client.setScreen(new TrackerScreen());
            }
            while (clearKey.consumeClick()) {
                Tracker.clear();
            }
            Tracker.tick();
        });

        HudRenderCallback.EVENT.register((graphics, tickDelta) -> renderHud(graphics));
        ContainerTrack.register();
        WorldMapMarker.register();
    }

    /** Key that opens the search screen for the item hovered in a container. */
    public static KeyMapping pickKey() {
        return pickKey;
    }

    private static void renderHud(GuiGraphics graphics) {
        Minecraft mc = Minecraft.getInstance();
        String line = Tracker.hudLine();
        if (line == null) {
            return;
        }
        Font font = mc.font;
        int center = graphics.guiWidth() / 2;
        graphics.drawString(font, line, center - font.width(line) / 2, 32, 0xFFFFFFFF, true);

        double angle = Tracker.angleRadians();
        if (!Double.isNaN(angle)) {
            drawArrow(graphics, center, 58, angle);
        }
    }

    /** Draws a triangle pointing along {@code angle} (0 = up, clockwise, radians). */
    private static void drawArrow(GuiGraphics graphics, int cx, int cy, double angle) {
        double dx = Math.sin(angle);
        double dy = -Math.cos(angle);
        double px = -dy;
        double py = dx;

        double tipX = cx + dx * 11;
        double tipY = cy + dy * 11;
        double baseX = cx - dx * 5;
        double baseY = cy - dy * 5;
        double half = 6.0;

        triangle(graphics,
                tipX + dx * 1.6, tipY + dy * 1.6,
                baseX - dx * 1.6 + px * (half + 1.4), baseY - dy * 1.6 + py * (half + 1.4),
                baseX - dx * 1.6 - px * (half + 1.4), baseY - dy * 1.6 - py * (half + 1.4),
                0xB0000000);
        triangle(graphics,
                tipX, tipY,
                baseX + px * half, baseY + py * half,
                baseX - px * half, baseY - py * half,
                0xFFFFC93C);
    }

    private static void triangle(GuiGraphics graphics,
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
                graphics.fill(x0, y, x1i, y + 1, color);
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
