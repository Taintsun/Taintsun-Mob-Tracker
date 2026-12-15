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
    private static KeyMapping markerKey;
    private static KeyMapping.Category category;

    @Override
    public void onInitializeClient() {
        category = KeyMapping.Category.register(Identifier.fromNamespaceAndPath(MOD_ID, "main"));

        openKey = KeyMappingHelper.registerKeyMapping(
                new KeyMapping("key.mobtracker.search", InputConstants.KEY_COMMA, category));
        clearKey = KeyMappingHelper.registerKeyMapping(
                new KeyMapping("key.mobtracker.stop", InputConstants.KEY_PERIOD, category));
        pickKey = KeyMappingHelper.registerKeyMapping(
                new KeyMapping("key.mobtracker.pick", InputConstants.KEY_LALT, category));
        markerKey = KeyMappingHelper.registerKeyMapping(
                new KeyMapping("key.mobtracker.markers", InputConstants.KEY_LBRACKET, category));

        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            while (openKey.consumeClick()) {
                client.gui.setScreen(new TrackerScreen());
            }
            while (clearKey.consumeClick()) {
                Tracker.clear();
            }
            while (markerKey.consumeClick()) {
                client.gui.setScreen(new MarkerHubScreen());
            }
            Tracker.tick();
        });

        HudElementRegistry.addLast(Identifier.fromNamespaceAndPath(MOD_ID, "hud"),
                (extractor, delta) -> renderHud(extractor,
                        delta == null ? 1.0F : delta.getGameTimeDeltaPartialTick(true)));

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

    private static void renderHud(GuiGraphicsExtractor g, float partialTick) {
        Minecraft mc = Minecraft.getInstance();
        String line = Tracker.hudLine();
        if (line == null) {
            return;
        }
        Font font = mc.font;
        if (!MarkerAssets.screenIndicator()) {
            int centerX = g.guiWidth() / 2;
            g.text(font, line, centerX - font.width(line) / 2, 32, 0xFFFFFFFF);
            double oldAngle = Tracker.angleRadians();
            if (!Double.isNaN(oldAngle)) {
                drawArrow(g, centerX, 58, oldAngle);
            }
            return;
        }
        WorldTarget target = projectedTarget(mc, g, partialTick);
        if (target == null) {
            int center = g.guiWidth() / 2;
            g.text(font, line, center - font.width(line) / 2, 32, 0xFFFFFFFF);
            return;
        }
        if (!smoothInit) {
            smoothX = target.x;
            smoothY = target.y;
            smoothInit = true;
        } else {
            double dxSmooth = target.x - smoothX;
            double dySmooth = target.y - smoothY;
            if (Math.abs(dxSmooth) + Math.abs(dySmooth) > g.guiWidth() * 0.25) {
                // 大跨度（模式切换、传送）直接吸附，避免漂移
                smoothX = target.x;
                smoothY = target.y;
            } else {
                smoothX += dxSmooth * 0.75;
                smoothY += dySmooth * 0.75;
            }
        }
        int ix = (int) Math.max(8, Math.min(Math.round(smoothX), g.guiWidth() - 8));
        int iy = (int) Math.max(8, Math.min(Math.round(smoothY), g.guiHeight() - 28));
        boolean hasImage = MarkerAssets.active(MarkerAssets.SCOPE_SCREEN);
        if (hasImage) {
            MarkerAssets.drawIcon(g, ix, iy, MarkerAssets.markerSize(MarkerAssets.SCOPE_SCREEN),
                    MarkerAssets.SCOPE_SCREEN);
        } else {
            // 未启用图片标点时，和小地图上的红点保持一致
            MinimapMarker.drawDot(g, ix, iy, 2.6);
        }
        String distance = Math.round(target.distance) + "m";
        g.text(font, distance, ix - font.width(distance) / 2, iy + 12, 0xFFE8E8E8);
    }

    /** Screen position of the tracked target: above its head when visible, on an ellipse otherwise. */
    private record WorldTarget(double x, double y, double angle, double distance,
                               double vx, double vy, double vz, double ndcX, double ndcY,
                               double anchorX, double anchorY, double anchorZ) {
    }

    private static int indicatorMode;      // 0 unknown, 1 on-screen, 2 edge
    private static double smoothX;
    private static double smoothY;
    private static boolean smoothInit;

    private static WorldTarget projectedTarget(Minecraft mc, GuiGraphicsExtractor g, float partialTick) {
        if (mc.player == null) {
            return null;
        }
        net.minecraft.world.entity.Entity live = Tracker.liveTarget();
        net.minecraft.world.phys.Vec3 pos;
        if (live != null) {
            net.minecraft.world.phys.AABB box = live.getBoundingBox();
            pos = new net.minecraft.world.phys.Vec3(box.getCenter().x, box.maxY + 0.02, box.getCenter().z);
        } else {
            pos = Tracker.lastKnownPos();
        }
        if (pos == null) {
            return null;
        }
        net.minecraft.world.phys.Vec3 eye = mc.player.getEyePosition(partialTick);
        double dx = pos.x - eye.x;
        double dy = pos.y - eye.y;
        double dz = pos.z - eye.z;
        double distance = Math.sqrt((pos.x - mc.player.getX()) * (pos.x - mc.player.getX())
                + (pos.y - mc.player.getY()) * (pos.y - mc.player.getY())
                + (pos.z - mc.player.getZ()) * (pos.z - mc.player.getZ()));

        float yaw = net.minecraft.util.Mth.lerp(partialTick, mc.player.yRotO, mc.player.getYRot());
        float pitch = net.minecraft.util.Mth.lerp(partialTick, mc.player.xRotO, mc.player.getXRot());
        // 用相机基向量直接求相机空间坐标（前 -Z、右 +X、上 +Y）
        double yawR = Math.toRadians(yaw);
        double pitchR = Math.toRadians(pitch);
        double sinY = Math.sin(yawR);
        double cosY = Math.cos(yawR);
        double sinP = Math.sin(pitchR);
        double cosP = Math.cos(pitchR);
        double fx = -sinY * cosP;
        double fy = -sinP;
        double fz = cosY * cosP;
        double rxAxis = -cosY;
        double rzAxis = -sinY;
        double uxAxis = -sinY * sinP;
        double uyAxis = cosP;
        double uzAxis = cosY * sinP;
        double vx = dx * rxAxis + dz * rzAxis;
        double vy = dx * uxAxis + dy * uyAxis + dz * uzAxis;
        double vz = -(dx * fx + dy * fy + dz * fz);
        org.joml.Vector3f v = new org.joml.Vector3f((float) vx, (float) vy, (float) vz);

        int w = g.guiWidth();
        int h = g.guiHeight();
        double fov = Math.max(30.0, mc.options.fov().get());
        double tanHalf = Math.tan(Math.toRadians(fov) / 2.0);
        double aspect = w / (double) h;

        if (v.z < -0.05) {
            double ndcX = (v.x / -v.z) / (tanHalf * aspect);
            double ndcY = (v.y / -v.z) / tanHalf;
            double limitX = indicatorMode == 1 ? 1.15 : 1.00;
            double limitY = indicatorMode == 1 ? 1.15 : 1.00;
            if (Math.abs(ndcX) <= limitX && Math.abs(ndcY) <= limitY) {
                indicatorMode = 1;
                double px = w / 2.0 * (1.0 + ndcX);
                double py = h / 2.0 * (1.0 - ndcY) - 6.0;
                return new WorldTarget(px, py, Math.atan2(v.x, -v.z), distance,
                        v.x, v.y, v.z, ndcX, ndcY, pos.x, pos.y, pos.z);
            }
        }
        indicatorMode = 2;
        double bearingDeg = Math.toDegrees(Math.atan2(-dx, dz));
        double relDeg = bearingDeg - mc.player.getYRot();
        relDeg = ((relDeg % 360.0) + 540.0) % 360.0 - 180.0;
        double angle = Math.toRadians(relDeg);
        double dirX;
        double dirUp;
        double planar = Math.hypot(v.x, v.y);
        if (v.z < -0.01 && planar > 1.0E-4) {
            // 在视野前方但超出画面：按投影方向（含上下）放置
            dirX = v.x / planar;
            dirUp = v.y / planar;
        } else {
            // 在身后/侧面：按水平方位放置
            dirX = Math.sin(angle);
            dirUp = Math.cos(angle);
        }
        double insetX = Math.max(48.0, w * 0.10);
        double insetY = Math.max(40.0, h * 0.10);
        double rx = Math.max(20.0, w / 2.0 - insetX);
        double ry = Math.max(20.0, h / 2.0 - insetY);
        double px = w / 2.0 + rx * dirX;
        double py = h / 2.0 - ry * dirUp;
        return new WorldTarget(px, py, angle, distance, v.x, v.y, v.z, 99, 99, pos.x, pos.y, pos.z);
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
