package dev.local.mobtracker;

import com.mojang.blaze3d.platform.InputConstants;
import dev.local.mobtracker.MinimapMarker;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RegisterKeyMappingsEvent;
import net.minecraftforge.client.event.RenderGuiEvent;
import net.minecraftforge.client.event.ScreenEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** Forge entry point (1.20.1): keys, HUD arrow, container shortcut and map markers. */
@Mod(MobTrackerForge.MOD_ID)
public final class MobTrackerForge {
    public static final String MOD_ID = "mobtracker";
    private static final Logger LOG = LoggerFactory.getLogger(MOD_ID);
    private static final String CATEGORY = "key.categories.mobtracker";

    private static KeyMapping openKey;
    private static KeyMapping clearKey;
    private static KeyMapping pickKey;

    public MobTrackerForge() {
        LOG.info("[mobtracker] forge 1.20.1 loaded");
        net.minecraftforge.common.MinecraftForge.EVENT_BUS.register(this);
    }

    public static KeyMapping pickKey() {
        return pickKey;
    }

    @Mod.EventBusSubscriber(modid = MOD_ID, bus = Mod.EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
    public static final class ModEvents {
        @SubscribeEvent
        public static void registerKeys(RegisterKeyMappingsEvent event) {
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
    }

    @SubscribeEvent
    public void clientTick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) {
            return;
        }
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

    @SubscribeEvent
    public void onRenderGui(RenderGuiEvent.Post event) {
        GuiGraphics graphics = event.getGuiGraphics();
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

        // 旧方案：小地图红点由 HUD 覆盖绘制（1.0.1 改成 Xaero 内部标点）
        if (XaeroBridge.isPresent() && Tracker.lastKnownPos() != null) {
            int rawSide = XaeroBridge.side();
            int guiScale = Math.max(1, Math.round((float) Minecraft.getInstance().getWindow().getWidth() / graphics.guiWidth()));
            int side = Math.max(16, rawSide / guiScale);
            int inset = 2;
            MinimapMarker.draw(graphics, XaeroBridge.left() + inset, XaeroBridge.top() + inset, side, side);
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
