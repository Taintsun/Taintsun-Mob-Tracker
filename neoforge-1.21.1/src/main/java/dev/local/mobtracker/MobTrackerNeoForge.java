package dev.local.mobtracker;

import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RegisterGuiLayersEvent;
import net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent;
import net.neoforged.neoforge.common.NeoForge;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** NeoForge entry point (1.21.1): keys, HUD arrow, container shortcut and map markers. */
@Mod(MobTrackerNeoForge.MOD_ID)
public final class MobTrackerNeoForge {
    public static final String MOD_ID = "mobtracker";
    private static final Logger LOG = LoggerFactory.getLogger(MOD_ID);
    private static final String CATEGORY = "key.categories.mobtracker";

    private static KeyMapping openKey;
    private static KeyMapping clearKey;
    private static KeyMapping pickKey;

    public MobTrackerNeoForge(IEventBus modBus, ModContainer container) {
        modBus.addListener(MobTrackerNeoForge::registerKeys);
        modBus.addListener(MobTrackerNeoForge::registerGuiLayers);
        NeoForge.EVENT_BUS.register(MobTrackerNeoForge.class);
        NeoForge.EVENT_BUS.register(ContainerTrack.class);
        NeoForge.EVENT_BUS.register(WorldMapMarker.class);
        LOG.info("[mobtracker] neoforge 1.21.1 loaded");
    }

    private static void registerKeys(RegisterKeyMappingsEvent event) {
        openKey = new KeyMapping("key.mobtracker.search", InputConstants.Type.KEYSYM,
                InputConstants.KEY_T, CATEGORY);
        clearKey = new KeyMapping("key.mobtracker.stop", InputConstants.Type.KEYSYM,
                InputConstants.KEY_Y, CATEGORY);
        pickKey = new KeyMapping("key.mobtracker.pick", InputConstants.Type.KEYSYM,
                InputConstants.KEY_LALT, CATEGORY);
        event.register(openKey);
        event.register(clearKey);
        event.register(pickKey);
    }

    private static void registerGuiLayers(RegisterGuiLayersEvent event) {
        event.registerAboveAll(
                ResourceLocation.fromNamespaceAndPath(MOD_ID, "hud"),
                (GuiGraphics graphics, net.minecraft.client.DeltaTracker delta) -> renderHud(graphics));
    }

    public static KeyMapping pickKey() {
        return pickKey;
    }

    @SubscribeEvent
    public static void clientTick(ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null) {
            return;
        }
        while (openKey != null && openKey.consumeClick()) {
            mc.setScreen(new TrackerScreen());
        }
        while (clearKey != null && clearKey.consumeClick()) {
            Tracker.clear();
        }
        Tracker.tick();
    }

    private static void renderHud(GuiGraphics graphics) {
        Minecraft mc = Minecraft.getInstance();
        String line = Tracker.hudLine();
        if (line == null) {
            return;
        }
        int center = graphics.guiWidth() / 2;
        graphics.drawString(mc.font, line, center - mc.font.width(line) / 2, 32, 0xFFFFFFFF, true);

        double angle = Tracker.angleRadians();
        if (!Double.isNaN(angle)) {
            drawArrow(graphics, center, 58, angle);
        }
    }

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
