package dev.local.mobtracker;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.phys.Vec3;

/**
 * Draws the tracked target on Xaero's minimap. The dot is rasterised with
 * per-pixel coverage so the edge pixels get partial alpha and the shape reads
 * as a circle instead of a 3x3 block.
 */
public final class MinimapMarker {
    private static final double INSIDE_RADIUS = 2.2;
    private static final double MIN_RADIUS = INSIDE_RADIUS * 0.5;

    private MinimapMarker() {
    }

    public static void draw(GuiGraphicsExtractor g, int rx, int ry, int rw, int rh) {
        if (rw <= 8 || rh <= 8) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer player = mc.player;
        Vec3 pos = Tracker.lastKnownPos();
        if (player == null || pos == null) {
            return;
        }

        double zoom = XaeroBridge.zoom();
        double px = (pos.x - player.getX()) / zoom;
        double py = (pos.z - player.getZ()) / zoom;

        // With "north locked" off, Xaero rotates the whole map by the player's yaw.
        // Rotate the world offset by the same angle so the dot keeps the real bearing.
        if (!XaeroBridge.northLocked(rw, rh)) {
            double angle = Math.toRadians(180.0 - player.getYRot());
            double cos = Math.cos(angle);
            double sin = Math.sin(angle);
            double rotX = px * cos - py * sin;
            double rotY = px * sin + py * cos;
            px = rotX;
            py = rotY;
        }

        double cx = rx + rw / 2.0;
        double cy = ry + rh / 2.0;
        double edge = Math.min(rw, rh) / 2.0 - 3.0;

        double len = Math.hypot(px, py);
        double x;
        double y;
        double dotRadius;
        if (len <= edge) {
            x = cx + px;
            y = cy + py;
            dotRadius = INSIDE_RADIUS;
        } else {
            x = cx + px / len * edge;
            y = cy + py / len * edge;
            // Farther away -> smaller dot, but never below half the normal size.
            dotRadius = Math.max(MIN_RADIUS, INSIDE_RADIUS * (edge / len));
        }

        if (MarkerAssets.active(MarkerAssets.SCOPE_MAP)) {
            drawImage(g, x, y);
        } else {
            drawDot(g, x, y, dotRadius);
        }
    }

    /** Draws the selected marker image centred on the target position. */
    public static void drawImage(GuiGraphicsExtractor g, double centerX, double centerY) {
        MarkerAssets.draw(g, centerX, centerY, MarkerAssets.SCOPE_MAP);
    }

    /** Draws the tracker dot (red circle with a dark outline) at screen coordinates. */
    public static void drawDot(GuiGraphicsExtractor g, double x, double y, double radius) {
        disc(g, x, y, radius + 0.9, 0x121212);
        disc(g, x, y, radius, 0xFF3838);
    }

    /**
     * Fills a circle with per-pixel coverage: edge pixels get partial alpha, which
     * gives a round silhouette even at a few pixels across (when GUI blending is on).
     */
    private static void disc(GuiGraphicsExtractor g, double cx, double cy, double radius, int rgb) {
        if (radius <= 0) {
            return;
        }
        int minX = (int) Math.floor(cx - radius) - 1;
        int minY = (int) Math.floor(cy - radius) - 1;
        int maxX = (int) Math.ceil(cx + radius) + 1;
        int maxY = (int) Math.ceil(cy + radius) + 1;
        for (int py = minY; py <= maxY; py++) {
            for (int px = minX; px <= maxX; px++) {
                double dx = px + 0.5 - cx;
                double dy = py + 0.5 - cy;
                double dist = Math.sqrt(dx * dx + dy * dy);
                double coverage = radius + 0.5 - dist;
                if (coverage <= 0) {
                    continue;
                }
                if (coverage > 1) {
                    coverage = 1;
                }
                int alpha = (int) Math.round(coverage * 255.0);
                int color = (alpha << 24) | (rgb & 0xFFFFFF);
                g.fill(px, py, px + 1, py + 1, color);
            }
        }
    }
}
