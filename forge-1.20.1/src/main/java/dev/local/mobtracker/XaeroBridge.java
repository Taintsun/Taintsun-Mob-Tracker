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

    /**
     * True when Xaero keeps the minimap north-up. When this is false the whole map is
     * rotated by the player's yaw, so markers have to be rotated the same way.
     */
    /**
     * Live minimap rectangle in GUI coordinates, taken from Xaero's own module session.
     * Returns null when the session is unavailable.
     */
    public static int[] renderRect(int screenWidth, double screenScale) {
        try {
            Class<?> sessionClass = Class.forName("xaero.common.XaeroMinimapSession");
            Object session = sessionClass.getMethod("getCurrentSession").invoke(null);
            if (session == null) {
                return null;
            }
            Object processor = session.getClass().getMethod("getMinimapProcessor").invoke(session);
            if (processor == null) {
                return null;
            }
            java.lang.reflect.Field field = processor.getClass().getDeclaredField("minimapSession");
            field.setAccessible(true);
            Object moduleSession = field.get(processor);
            if (moduleSession == null) {
                return null;
            }
            Class<?> cls = moduleSession.getClass();
            int x = (Integer) cls.getMethod("getEffectiveX", int.class, double.class)
                    .invoke(moduleSession, screenWidth, screenScale);
            int y = (Integer) cls.getMethod("getEffectiveY", int.class, double.class)
                    .invoke(moduleSession, screenWidth, screenScale);
            int w = (Integer) cls.getMethod("getWidth", double.class).invoke(moduleSession, screenScale);
            int h = (Integer) cls.getMethod("getHeight", double.class).invoke(moduleSession, screenScale);
            return new int[]{x, y, w, h};
        } catch (Throwable ignored) {
            return null;
        }
    }

    /** Temporary probe: dumps every layout value we can read so the math can be verified. */
    public static String probe(int guiWidth, int guiHeight, double scale) {
        StringBuilder sb = new StringBuilder();
        try {
            Class<?> sessionClass = Class.forName("xaero.common.XaeroMinimapSession");
            Object session = sessionClass.getMethod("getCurrentSession").invoke(null);
            Object processor = session.getClass().getMethod("getMinimapProcessor").invoke(session);
            java.lang.reflect.Field field = processor.getClass().getDeclaredField("minimapSession");
            field.setAccessible(true);
            Object ms = field.get(processor);
            Class<?> c = ms.getClass();
            sb.append("class=").append(c.getSimpleName());
            int physW = (int) Math.round(guiWidth * scale);
            sb.append(" effGui=").append(c.getMethod("getEffectiveX", int.class, double.class).invoke(ms, guiWidth, scale))
              .append(",").append(c.getMethod("getEffectiveY", int.class, double.class).invoke(ms, guiWidth, scale));
            sb.append(" effPhys=").append(c.getMethod("getEffectiveX", int.class, double.class).invoke(ms, physW, scale))
              .append(",").append(c.getMethod("getEffectiveY", int.class, double.class).invoke(ms, physW, scale));
            sb.append(" w1=").append(c.getMethod("getWidth", double.class).invoke(ms, 1.0))
              .append(" h1=").append(c.getMethod("getHeight", double.class).invoke(ms, 1.0));
            sb.append(" wS=").append(c.getMethod("getWidth", double.class).invoke(ms, scale))
              .append(" hS=").append(c.getMethod("getHeight", double.class).invoke(ms, scale));
            sb.append(" centered=").append(c.getMethod("isCentered").invoke(ms))
              .append(" flipH=").append(c.getMethod("isFlippedHor").invoke(ms))
              .append(" flipV=").append(c.getMethod("isFlippedVer").invoke(ms));
            sb.append(" gui=").append(guiWidth).append("x").append(guiHeight).append(" scale=").append(scale);
        } catch (Throwable t) {
            sb.append("probe failed: ").append(t);
        }
        return sb.toString();
    }

    public static boolean northLocked(int width, int height) {
        try {
            Class<?> utils = Class.forName("xaero.hud.minimap.config.util.MinimapConfigClientUtils");
            Object value = utils.getMethod("getEffectiveNorthLocked", int.class, int.class)
                    .invoke(null, width, height);
            if (value instanceof Boolean locked) {
                return locked;
            }
        } catch (Throwable ignored) {
        }
        // Unknown: assume north-up, which is the behaviour of older versions.
        return true;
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
