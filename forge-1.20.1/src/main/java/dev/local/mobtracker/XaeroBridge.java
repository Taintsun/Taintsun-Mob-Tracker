package dev.local.mobtracker;

import net.minecraft.client.Minecraft;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

/**
 * Minimal, reflection-only access to Xaero's minimap. If classes or methods are missing
 * every call returns a neutral value.
 *
 * <p>Forge 1.20.1 has no mixins, so the minimap rectangle is read from Xaero's HUD config
 * file ({@code config/xaerohud.txt}) instead of from its renderer.</p>
 */
public final class XaeroBridge {
    private static final int DEFAULT_SIDE = 175;
    private static final int MARGIN = 2;

    private static Boolean present;
    private static int cachedSide = -1;
    private static int[] cachedPos;
    private static long cachedAt;

    private XaeroBridge() {
    }

    public static boolean isPresent() {
        if (present == null) {
            try {
                Class.forName("xaero.common.XaeroMinimapSession");
                present = Boolean.TRUE;
            } catch (Throwable t) {
                present = Boolean.FALSE;
            }
        }
        return present;
    }

    public static int side() {
        if (cachedSide > 0) {
            return cachedSide;
        }
        int side = DEFAULT_SIDE;
        try {
            Class<?> sessionClass = Class.forName("xaero.common.XaeroMinimapSession");
            Object session = sessionClass.getMethod("getCurrentSession").invoke(null);
            if (session != null) {
                Object processor = session.getClass().getMethod("getMinimapProcessor").invoke(session);
                if (processor != null) {
                    Object value = processor.getClass().getMethod("getMinimapSize").invoke(processor);
                    if (value instanceof Integer i && i > 0) {
                        side = i;
                    }
                }
            }
        } catch (Throwable ignored) {
            // keep default
        }
        cachedSide = side;
        return side;
    }

    public static double zoom() {
        try {
            Class<?> sessionClass = Class.forName("xaero.common.XaeroMinimapSession");
            Object session = sessionClass.getMethod("getCurrentSession").invoke(null);
            if (session != null) {
                Object processor = session.getClass().getMethod("getMinimapProcessor").invoke(session);
                if (processor != null) {
                    Object value = processor.getClass().getMethod("getMinimapZoom").invoke(processor);
                    if (value instanceof Double d && d > 0) {
                        return d;
                    }
                }
            }
        } catch (Throwable ignored) {
            // fall through
        }
        return 1.0;
    }

    public static int left() {
        return position()[0];
    }

    public static int top() {
        return position()[1];
    }

    private static int[] position() {
        if (cachedPos != null && System.currentTimeMillis() - cachedAt < 2000L) {
            return cachedPos;
        }
        int x = MARGIN;
        int y = MARGIN;
        try {
            Minecraft mc = Minecraft.getInstance();
            if (mc != null) {
                Path cfg = mc.gameDirectory.toPath().resolve("config").resolve("xaerohud.txt");
                if (Files.isRegularFile(cfg)) {
                    List<String> lines = Files.readAllLines(cfg, StandardCharsets.UTF_8);
                    for (String line : lines) {
                        if (line.contains("id=xaerominimap:minimap")) {
                            x = intField(line, "x=", x);
                            y = intField(line, "y=", y);
                            break;
                        }
                    }
                }
            }
        } catch (Throwable ignored) {
            // keep defaults
        }
        cachedPos = new int[]{x, y};
        cachedAt = System.currentTimeMillis();
        return cachedPos;
    }

    private static int intField(String line, String key, int fallback) {
        int idx = line.indexOf(key);
        if (idx < 0) {
            return fallback;
        }
        int start = idx + key.length();
        int end = start;
        while (end < line.length() && (Character.isDigit(line.charAt(end)) || line.charAt(end) == '-')) {
            end++;
        }
        try {
            return Integer.parseInt(line.substring(start, end));
        } catch (Throwable t) {
            return fallback;
        }
    }
}
