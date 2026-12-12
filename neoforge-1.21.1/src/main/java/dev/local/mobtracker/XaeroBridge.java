package dev.local.mobtracker;

/**
 * Minimal, reflection-only access to Xaero's minimap. No mixins: if the classes or
 * methods are missing (different mod version, mod absent) every call simply returns
 * a neutral value and the marker is not drawn.
 */
public final class XaeroBridge {
    private static final int DEFAULT_SIDE = 175;
    private static final int MARGIN = 2;

    private static Boolean present;
    private static int cachedSide = -1;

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

    /** Minimap side length in GUI pixels. */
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
                    if (value instanceof Number number) {
                        int size = number.intValue();
                        if (size > 16 && size < 1000) {
                            side = size;
                        }
                    }
                }
            }
        } catch (Throwable ignored) {
        }
        cachedSide = side;
        return side;
    }

    /** Blocks per pixel. */
    public static double zoom() {
        try {
            Class<?> sessionClass = Class.forName("xaero.common.XaeroMinimapSession");
            Object session = sessionClass.getMethod("getCurrentSession").invoke(null);
            if (session != null) {
                Object processor = session.getClass().getMethod("getMinimapProcessor").invoke(session);
                if (processor != null) {
                    Object value = processor.getClass().getMethod("getMinimapZoom").invoke(processor);
                    if (value instanceof Number number) {
                        double zoom = number.doubleValue();
                        if (zoom > 0 && zoom < 64) {
                            return zoom;
                        }
                    }
                }
            }
        } catch (Throwable ignored) {
        }
        return 1.0;
    }

    /**
     * True when Xaero keeps the minimap north-up. When this is false the whole map is
     * rotated by the player's yaw, so markers have to be rotated the same way.
     */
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

    /** Screen rect {x, y, side, side} of the top-right minimap, or null. */
    public static int[] rect(int guiWidth) {
        int side = side();
        if (side <= 16 || guiWidth <= 0) {
            return null;
        }
        return new int[]{guiWidth - side - MARGIN, MARGIN, side, side};
    }
}
