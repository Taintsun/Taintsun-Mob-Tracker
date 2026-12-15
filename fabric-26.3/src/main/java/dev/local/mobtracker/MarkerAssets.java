package dev.local.mobtracker;

import com.mojang.blaze3d.platform.NativeImage;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.client.renderer.texture.TextureManager;
import net.minecraft.resources.Identifier;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.nio.charset.StandardCharsets;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Marker images: every PNG inside {@code config/mobtracker/markers/} becomes a
 * selectable marker. Optional per-file edits (crop / rotate / flip) are baked into
 * a texture once, so drawing stays a single blit.
 */
public final class MarkerAssets {
    private static List<String> names = List.of();
    /** 0 = 地图（小地图/世界地图），1 = 全屏指示器。 */
    public static final int SCOPE_MAP = 0;
    public static final int SCOPE_SCREEN = 1;

    private static String selected;
    private static boolean enabled;
    private static boolean square = true;
    private static int markerSize = 12;

    private static String selectedScreen;
    private static boolean enabledScreen;
    private static boolean squareScreen = true;
    private static int markerSizeScreen = 18;
    private static boolean followMap;
    private static boolean followScreen;
    private static boolean configLoaded;
    private static boolean screenIndicator = false;

    private static final Map<String, Loaded> RAW = new HashMap<>();
    private static final Map<String, Loaded> BAKED = new HashMap<>();
    private static final Map<String, int[]> SRC = new HashMap<>();
    private static final Map<String, int[]> SRC_DIM = new HashMap<>();
    private static final Map<String, Edit> EDITS = new HashMap<>();

    /** Crop rectangle in source pixels plus orientation. */
    public static final class Edit {
        public int x;
        public int y;
        public int w;
        public int h;
        public float rot;
        public boolean flipH;
        public boolean flipV;
        public float viewZoom = 1F;
        public float viewPanX;
        public float viewPanY;

        public Edit(int x, int y, int w, int h, float rot, boolean flipH, boolean flipV) {
            this.x = x;
            this.y = y;
            this.w = w;
            this.h = h;
            this.rot = rot;
            this.flipH = flipH;
            this.flipV = flipV;
        }

        public boolean isIdentity() {
            return Math.abs(rot) < 0.01F && !flipH && !flipV && x == 0 && y == 0 && w <= 0 && h <= 0;
        }

        String key() {
            return x + "," + y + "," + w + "," + h + "," + Math.round(rot * 10) + "," + flipH + "," + flipV;
        }
    }

    private static final class Loaded {
        final Identifier id;
        final int w;
        final int h;
        final long mtime;

        Loaded(Identifier id, int w, int h, long mtime) {
            this.id = id;
            this.w = w;
            this.h = h;
            this.mtime = mtime;
        }
    }

    private MarkerAssets() {
    }

    public static Path directory() {
        return Minecraft.getInstance().gameDirectory.toPath()
                .resolve("config").resolve("mobtracker").resolve("markers");
    }

    private static Path configFile() {
        return directory().getParent().resolve("marker.json");
    }

    /** First run: drop the built-in sample markers into the markers folder. */
    private static boolean seeded;

    private static void seedDefaults() {
        if (seeded) {
            return;
        }
        seeded = true;
        try {
            Path dir = directory();
            if (Files.isDirectory(dir)) {
                try (var stream = Files.list(dir)) {
                    if (stream.findAny().isPresent()) {
                        return;      // 已经有图片，不打扰用户
                    }
                }
            }
            Files.createDirectories(dir);
            copyResource("sample-blue-cross.png", dir.resolve("marker-sample-blue-cross.png"));
            copyResource("sample-red-diamond.png", dir.resolve("marker-sample-red-diamond.png"));
        } catch (Throwable ignored) {
            // harmless
        }
    }

    private static void copyResource(String resource, Path target) {
        try (var in = MarkerAssets.class.getResourceAsStream("/assets/mobtracker/" + resource)) {
            if (in != null && !Files.exists(target)) {
                Files.copy(in, target);
            }
        } catch (Throwable ignored) {
            // harmless
        }
    }

    public static synchronized List<String> refresh() {
        seedDefaults();
        List<String> out = new ArrayList<>();
        try {
            Files.createDirectories(directory());
            try (DirectoryStream<Path> stream = Files.newDirectoryStream(directory())) {
                for (Path path : stream) {
                    String file = path.getFileName().toString().toLowerCase();
                    for (String ext : new String[]{"png", "jpg", "jpeg", "bmp", "gif", "webp", "avif"}) {
                        if (file.endsWith("." + ext)) {
                            out.add(path.getFileName().toString());
                            break;
                        }
                    }
                }
            }
        } catch (Throwable ignored) {
            // keep empty list
        }
        out.sort(String::compareToIgnoreCase);
        names = out;
        if (selected == null || !names.contains(selected)) {
            selected = names.isEmpty() ? null : names.get(0);
        }
        return names;
    }

    public static synchronized List<String> names() {
        if (names.isEmpty()) {
            refresh();
        }
        return names;
    }

    public static synchronized String selected() {
        return selected(SCOPE_MAP);
    }

    public static synchronized String selected(int scope) {
        ensureConfigLoaded();
        int s = resolve(scope);
        return s == SCOPE_SCREEN ? selectedScreen : selected;
    }

    public static synchronized boolean enabled() {
        return enabled(SCOPE_MAP);
    }

    public static synchronized boolean enabled(int scope) {
        ensureConfigLoaded();
        int s = resolve(scope);
        return s == SCOPE_SCREEN ? enabledScreen : enabled;
    }

    public static synchronized void setEnabled(boolean value) {
        setEnabled(SCOPE_MAP, value);
    }

    public static synchronized void setEnabled(int scope, boolean value) {
        ensureConfigLoaded();
        breakFollow(scope);
        if (scope == SCOPE_SCREEN) {
            enabledScreen = value;
        } else {
            enabled = value;
        }
        saveConfig();
    }

    public static synchronized boolean square() {
        return square(SCOPE_MAP);
    }

    public static synchronized boolean square(int scope) {
        ensureConfigLoaded();
        int s = resolve(scope);
        return s == SCOPE_SCREEN ? squareScreen : square;
    }

    public static synchronized void setSquare(boolean value) {
        setSquare(SCOPE_MAP, value);
    }

    public static synchronized void setSquare(int scope, boolean value) {
        ensureConfigLoaded();
        breakFollow(scope);
        if (scope == SCOPE_SCREEN) {
            squareScreen = value;
        } else {
            square = value;
        }
        saveConfig();
    }

    public static synchronized int markerSize() {
        return markerSize(SCOPE_MAP);
    }

    public static synchronized int markerSize(int scope) {
        ensureConfigLoaded();
        int s = resolve(scope);
        return s == SCOPE_SCREEN ? markerSizeScreen : markerSize;
    }

    public static synchronized void setMarkerSize(int value) {
        setMarkerSize(SCOPE_MAP, value);
    }

    public static synchronized void setMarkerSize(int scope, int value) {
        ensureConfigLoaded();
        breakFollow(scope);
        int v = Math.max(6, Math.min(48, value)) & ~1;
        if (scope == SCOPE_SCREEN) {
            markerSizeScreen = v;
        } else {
            markerSize = v;
        }
        saveConfig();
    }

    /** 某个作用域是否跟随对面（每侧各自一个开关）。 */
    public static synchronized boolean follow(int scope) {
        ensureConfigLoaded();
        return scope == SCOPE_SCREEN ? followScreen : followMap;
    }

    /** 打开/关闭跟随；打开时不需要复制数据，读取会自动转向对面。 */
    public static synchronized void setFollow(int scope, boolean value) {
        if (scope == SCOPE_SCREEN) {
            followScreen = value;
        } else {
            followMap = value;
        }
        saveConfig();
    }

    /** 实际读取数据用的作用域：跟随开启时指向对面。 */
    private static int resolve(int scope) {
        return follow(scope) ? (scope == SCOPE_SCREEN ? SCOPE_MAP : SCOPE_SCREEN) : scope;
    }

    /**
     * 跟随时一旦发生编辑：把对面那套快照到自己身上（含编辑参数），
     * 然后关掉跟随，后续编辑只影响自己。
     */
    private static void breakFollow(int scope) {
        if (!follow(scope)) {
            return;
        }
        int other = scope == SCOPE_SCREEN ? SCOPE_MAP : SCOPE_SCREEN;
        boolean en = other == SCOPE_SCREEN ? enabledScreen : enabled;
        boolean sq = other == SCOPE_SCREEN ? squareScreen : square;
        int size = other == SCOPE_SCREEN ? markerSizeScreen : markerSize;
        String sel = other == SCOPE_SCREEN ? selectedScreen : selected;

        if (scope == SCOPE_SCREEN) {
            enabledScreen = en;
            squareScreen = sq;
            markerSizeScreen = size;
            selectedScreen = sel;
        } else {
            enabled = en;
            square = sq;
            markerSize = size;
            selected = sel;
        }

        // 复制对面作用域的全部编辑参数
        String fromPrefix = other == SCOPE_SCREEN ? "s:" : "m:";
        String toPrefix = scope == SCOPE_SCREEN ? "s:" : "m:";
        Map<String, Edit> copied = new HashMap<>();
        for (Map.Entry<String, Edit> e : EDITS.entrySet()) {
            if (e.getKey().startsWith(fromPrefix)) {
                copied.put(toPrefix + e.getKey().substring(2), e.getValue());
            }
        }
        for (Map.Entry<String, Edit> e : copied.entrySet()) {
            EDITS.put(e.getKey(), e.getValue());
        }
        BAKED.clear();

        if (scope == SCOPE_SCREEN) {
            followScreen = false;
        } else {
            followMap = false;
        }
    }

    /** True = 全屏椭圆指示；false = 顶部固定箭头。 */
    public static synchronized boolean screenIndicator() {
        ensureConfigLoaded();
        return screenIndicator;
    }

    public static synchronized void setScreenIndicator(boolean value) {
        screenIndicator = value;
        saveConfig();
    }

    public static synchronized void select(String name) {
        select(SCOPE_MAP, name);
    }

    public static synchronized void select(int scope, String name) {
        ensureConfigLoaded();
        breakFollow(scope);
        if (scope == SCOPE_SCREEN) {
            selectedScreen = name;
        } else {
            selected = name;
        }
        saveConfig();
    }

    // ---- edits ----

    private static String editKey(int scope, String name) {
        return (scope == SCOPE_SCREEN ? "s:" : "m:") + name;
    }

    public static synchronized Edit edit(String name) {
        return edit(SCOPE_MAP, name);
    }

    public static synchronized Edit edit(int scope, String name) {
        ensureConfigLoaded();
        return name == null ? null : EDITS.get(editKey(resolve(scope), name));
    }

    public static synchronized void setEdit(int scope, String name, Edit edit) {
        if (name == null) {
            return;
        }
        ensureConfigLoaded();
        breakFollow(scope);
        String key = editKey(scope, name);
        if (edit == null || edit.isIdentity()) {
            EDITS.remove(key);
        } else {
            EDITS.put(key, edit);
        }
        BAKED.clear();
        saveConfig();
    }

    public static synchronized void setEdit(String name, Edit edit) {
        setEdit(SCOPE_MAP, name, edit);
    }

    /** Source size of the PNG (before any edit). */
    public static synchronized int[] sourceSize(String name) {
        int[] dim = sourceDim(name);
        return dim == null ? new int[]{0, 0} : dim;
    }

    public static synchronized int imageWidth() {
        Loaded l = texture(selected());
        return l == null ? 0 : l.w;
    }

    public static synchronized int imageHeight() {
        Loaded l = texture(selected());
        return l == null ? 0 : l.h;
    }

    public static synchronized boolean active() {
        return active(SCOPE_MAP);
    }

    public static synchronized boolean active(int scope) {
        return enabled(scope) && texture(scope, selected(scope)) != null;
    }

    public static synchronized boolean hasImage() {
        return hasImage(SCOPE_MAP);
    }

    public static synchronized boolean hasImage(int scope) {
        return texture(scope, selected(scope)) != null;
    }

    // ---- drawing ----

    public static void draw(GuiGraphicsExtractor g, double centerX, double centerY) {
        draw(g, centerX, centerY, SCOPE_MAP);
    }

    public static void draw(GuiGraphicsExtractor g, double centerX, double centerY, int scope) {
        Loaded image = texture(scope, selected(scope));
        if (image == null) {
            return;
        }
        int[] size = fit(markerSize(scope), square(scope), image);
        blit(g, image, (int) Math.round(centerX) - size[0] / 2,
                (int) Math.round(centerY) - size[1] / 2, size[0], size[1]);
    }

    public static void drawAt(GuiGraphicsExtractor g, String name, double centerX, double centerY) {
        drawAt(g, name, centerX, centerY, SCOPE_MAP);
    }

    public static void drawAt(GuiGraphicsExtractor g, String name, double centerX, double centerY, int scope) {
        Loaded image = texture(scope, name);
        if (image == null) {
            return;
        }
        int[] size = fit(markerSize(scope), square(scope), image);
        blit(g, image, (int) Math.round(centerX) - size[0] / 2,
                (int) Math.round(centerY) - size[1] / 2, size[0], size[1]);
    }

    /** Draws the selected marker as a fixed-size HUD icon (used by the on-screen indicator). */
    public static void drawIcon(GuiGraphicsExtractor g, double centerX, double centerY, int size) {
        drawIcon(g, centerX, centerY, size, SCOPE_SCREEN);
    }

    public static void drawIcon(GuiGraphicsExtractor g, double centerX, double centerY, int size, int scope) {
        Loaded image = texture(scope, selected(scope));
        if (image == null) {
            return;
        }
        int w = size;
        int h = size;
        if (!square(scope)) {
            if (image.w >= image.h) {
                h = Math.max(1, Math.round(size * (float) image.h / image.w));
            } else {
                w = Math.max(1, Math.round(size * (float) image.w / image.h));
            }
        }
        blit(g, image, (int) Math.round(centerX) - w / 2,
                (int) Math.round(centerY) - h / 2, w, h);
    }

    public static void drawFile(GuiGraphicsExtractor g, String name,
                                int boxX, int boxY, int boxW, int boxH) {
        Loaded image = texture(name);
        if (image == null) {
            return;
        }
        double scale = Math.min(boxW / (double) image.w, boxH / (double) image.h);
        int w = Math.max(1, (int) Math.round(image.w * scale));
        int h = Math.max(1, (int) Math.round(image.h * scale));
        blit(g, image, boxX + (boxW - w) / 2, boxY + (boxH - h) / 2, w, h);
    }

    /** Draws the raw source image (the editor ignores the current edit). */
    public static void drawSource(GuiGraphicsExtractor g, String name,
                                  int boxX, int boxY, int boxW, int boxH) {
        Loaded image = rawTexture(name);
        if (image == null) {
            return;
        }
        double scale = Math.min(boxW / (double) image.w, boxH / (double) image.h);
        int w = Math.max(1, (int) Math.round(image.w * scale));
        int h = Math.max(1, (int) Math.round(image.h * scale));
        blit(g, image, boxX + (boxW - w) / 2, boxY + (boxH - h) / 2, w, h);
    }

    /** Draws an arbitrary edit result into a box (editor preview). */
    public static void drawEdit(GuiGraphicsExtractor g, String name, Edit edit,
                                int boxX, int boxY, int boxW, int boxH) {
        if (name == null || edit == null) {
            return;
        }
        if (edit.isIdentity()) {
            drawSource(g, name, boxX, boxY, boxW, boxH);
            return;
        }
        Loaded image = textureFor(name, edit);
        if (image == null) {
            return;
        }
        double scale = Math.min(boxW / (double) image.w, boxH / (double) image.h);
        int w = Math.max(1, (int) Math.round(image.w * scale));
        int h = Math.max(1, (int) Math.round(image.h * scale));
        blit(g, image, boxX + (boxW - w) / 2, boxY + (boxH - h) / 2, w, h);
    }

    /** Draws a transformed image stretched into an exact screen rect (editor viewport). */
    public static void drawStretched(GuiGraphicsExtractor g, String name, Edit edit,
                                     int x, int y, int w, int h) {
        Loaded image = textureFor(name, edit);
        if (image == null || w < 1 || h < 1) {
            return;
        }
        blit(g, image, x, y, w, h);
    }

    /** Draws the edit result filled into the box (centre crop, may clip edges). */
    public static void drawEditFill(GuiGraphicsExtractor g, String name, Edit edit,
                                    int x, int y, int w, int h) {
        Loaded image = textureFor(name, edit);
        if (image == null || w < 1 || h < 1) {
            return;
        }
        double scale = Math.max(w / (double) image.w, h / (double) image.h);
        int dw = Math.max(1, (int) Math.round(image.w * scale));
        int dh = Math.max(1, (int) Math.round(image.h * scale));
        int dx = x - (dw - w) / 2;
        int dy = y - (dh - h) / 2;
        g.enableScissor(x, y, x + w, y + h);
        blit(g, image, dx, dy, dw, dh);
        g.disableScissor();
    }

    /** Texture for a specific (not yet saved) edit, used by the editor preview. */
    public static synchronized Loaded textureFor(String name, Edit edit) {
        if (name == null) {
            return null;
        }
        if (edit == null || edit.isIdentity()) {
            return rawTexture(name);
        }
        String key = name + '|' + edit.key();
        Loaded cached = BAKED.get(key);
        if (cached != null) {
            return cached;
        }
        return bake(name, edit, key);
    }

    private static int[] fit(int size, boolean square, Loaded image) {
        if (square) {
            return new int[]{size, size};
        }
        if (image.w >= image.h) {
            return new int[]{size, Math.max(1, Math.round(size * (float) image.h / image.w))};
        }
        return new int[]{Math.max(1, Math.round(size * (float) image.w / image.h)), size};
    }

    private static void blit(GuiGraphicsExtractor g, Loaded image, int x, int y, int w, int h) {
        g.blit(RenderPipelines.GUI_TEXTURED, image.id, x, y, 0.0F, 0.0F,
                w, h, image.w, image.h, image.w, image.h, 0xFFFFFFFF);
    }

    // ---- textures ----

    private static synchronized Loaded texture(String name) {
        return texture(SCOPE_MAP, name);
    }

    private static synchronized Loaded texture(int scope, String name) {
        if (name == null) {
            return null;
        }
        Edit edit = edit(scope, name);
        if (edit == null || edit.isIdentity()) {
            return rawTexture(name);
        }
        String key = name + '|' + edit.key();
        Loaded cached = BAKED.get(key);
        if (cached != null) {
            return cached;
        }
        return bake(name, edit, key);
    }

    private static synchronized Loaded rawTexture(String name) {
        try {
            Path file = directory().resolve(name);
            if (!Files.isRegularFile(file)) {
                return null;
            }
            long mtime = Files.getLastModifiedTime(file).toMillis();
            Loaded cached = RAW.get(name);
            if (cached != null && cached.mtime == mtime) {
                return cached;
            }
            Identifier id = Identifier.fromNamespaceAndPath("mobtracker",
                    "dynamic/raw/" + Integer.toHexString((name + mtime).hashCode() & 0x7fffffff));
            BufferedImage decoded = decodeAny(file);
            if (decoded == null) {
                return null;
            }
            int dw = Math.max(1, decoded.getWidth());
            int dh = Math.max(1, decoded.getHeight());
            int[] argbPixels = new int[dw * dh];
            decoded.getRGB(0, 0, dw, dh, argbPixels, 0, dw);
            NativeImage nativeImage = new NativeImage(dw, dh, false);
            for (int py = 0; py < dh; py++) {
                for (int px = 0; px < dw; px++) {
                    int argb = argbPixels[py * dw + px];
                    int abgr = (argb & 0xFF00FF00) | ((argb & 0xFF) << 16) | ((argb >>> 16) & 0xFF);
                    nativeImage.setPixelABGR(px, py, abgr);
                }
            }
            DynamicTexture texture = new DynamicTexture(() -> "mobtracker marker", nativeImage);
            TextureManager manager = Minecraft.getInstance().getTextureManager();
            manager.register(id, texture);
            texture.upload();
            Loaded loaded = new Loaded(id, dw, dh, mtime);
            RAW.put(name, loaded);
            return loaded;
        } catch (Throwable t) {
            System.out.println("[mobtracker] marker image failed: " + t);
            return null;
        }
    }

    private static Loaded bake(String name, Edit edit, String key) {
        int[] dim = sourceDim(name);
        int[] src = SRC.get(name);
        if (dim == null || src == null) {
            return null;
        }
        int sw = dim[0];
        int sh = dim[1];
        double rad = Math.toRadians(edit.rot);
        double cos = Math.cos(rad);
        double sin = Math.sin(rad);
        boolean noRot = Math.abs(edit.rot) < 0.01F;
        int rw;
        int rh;
        if (noRot) {
            rw = sw;
            rh = sh;
        } else {
            rw = Math.max(1, (int) Math.ceil(Math.abs(sw * cos) + Math.abs(sh * sin)));
            rh = Math.max(1, (int) Math.ceil(Math.abs(sw * sin) + Math.abs(sh * cos)));
        }
        // 第一步：整图旋转 / 镜像
        int[] canvas = new int[rw * rh];
        double halfW = rw / 2.0;
        double halfH = rh / 2.0;
        for (int oy = 0; oy < rh; oy++) {
            for (int ox = 0; ox < rw; ox++) {
                int fx = edit.flipH ? rw - 1 - ox : ox;
                int fy = edit.flipV ? rh - 1 - oy : oy;
                int sx;
                int sy;
                if (noRot) {
                    sx = fx;
                    sy = fy;
                } else {
                    double px = fx + 0.5 - halfW;
                    double py = fy + 0.5 - halfH;
                    double rx = px * cos + py * sin;
                    double ry = -px * sin + py * cos;
                    sx = (int) Math.floor(rx + sw / 2.0);
                    sy = (int) Math.floor(ry + sh / 2.0);
                }
                int argb = 0;
                if (sx >= 0 && sy >= 0 && sx < sw && sy < sh) {
                    argb = src[sy * sw + sx];
                }
                canvas[oy * rw + ox] = argb;
            }
        }
        // 第二步：在旋转后的画布上裁剪（允许越界，越界部分透明）
        int cx = edit.x;
        int cy = edit.y;
        int cw = edit.w <= 0 ? rw - cx : edit.w;
        int ch = edit.h <= 0 ? rh - cy : edit.h;
        cw = Math.max(1, Math.min(cw, 4096));
        ch = Math.max(1, Math.min(ch, 4096));
        try {
            NativeImage out = new NativeImage(cw, ch, false);
            for (int y = 0; y < ch; y++) {
                for (int x = 0; x < cw; x++) {
                    int gx = cx + x;
                    int gy = cy + y;
                    int argb = (gx >= 0 && gy >= 0 && gx < rw && gy < rh)
                            ? canvas[gy * rw + gx] : 0;
                    int abgr = (argb & 0xFF00FF00) | ((argb & 0xFF) << 16) | ((argb >>> 16) & 0xFF);
                    out.setPixelABGR(x, y, abgr);
                }
            }
            Identifier id = Identifier.fromNamespaceAndPath("mobtracker",
                    "dynamic/baked/" + Integer.toHexString(key.hashCode() & 0x7fffffff));
            DynamicTexture texture = new DynamicTexture(() -> "mobtracker marker", out);
            Minecraft.getInstance().getTextureManager().register(id, texture);
            texture.upload();
            Loaded loaded = new Loaded(id, cw, ch, 0L);
            BAKED.put(key, loaded);
            return loaded;
        } catch (Throwable t) {
            System.out.println("[mobtracker] marker bake failed: " + t);
            return null;
        }
    }

    private static Path cacheDir() {
        Path dir = directory().getParent().resolve(".cache");
        try {
            Files.createDirectories(dir);
        } catch (Throwable ignored) {
            // best effort
        }
        return dir;
    }

    /** Decodes AVIF through the Windows imaging stack, caching a PNG copy. */
    private static Path convertToPng(Path source) {
        try {
            String fileName = source.getFileName().toString();
            int dot = fileName.lastIndexOf('.');
            String base = dot > 0 ? fileName.substring(0, dot) : fileName;
            long mtime = Files.getLastModifiedTime(source).toMillis();
            String key = Integer.toHexString((fileName + mtime).hashCode() & 0x7fffffff);
            Path cached = cacheDir().resolve("avif-" + key + ".png");
            if (Files.isRegularFile(cached) && Files.size(cached) > 0) {
                return cached;
            }
            Path script = cacheDir().resolve("avif2png.ps1");
            if (!Files.isRegularFile(script)) {
                try (java.io.InputStream in = MarkerAssets.class.getResourceAsStream(
                        "/assets/mobtracker/avif2png.ps1")) {
                    if (in == null) {
                        return null;
                    }
                    Files.copy(in, script, StandardCopyOption.REPLACE_EXISTING);
                }
            }
            // Windows.Storage 对非 ASCII 路径不稳定，先复制到缓存目录的纯 ASCII 名称
            Path staged = cacheDir().resolve("avif-src-" + key + ".bin");
            Files.copy(source, staged, StandardCopyOption.REPLACE_EXISTING);
            Path output = cacheDir().resolve("avif-out-" + key + ".png");
            ProcessBuilder pb = new ProcessBuilder(
                    "powershell", "-NoProfile", "-ExecutionPolicy", "Bypass",
                    "-File", script.toAbsolutePath().toString(),
                    "-Src", staged.toAbsolutePath().toString(),
                    "-Dst", output.toAbsolutePath().toString());
            pb.redirectErrorStream(true);
            Process process = pb.start();
            boolean finished = process.waitFor(25, java.util.concurrent.TimeUnit.SECONDS);
            if (!finished) {
                process.destroyForcibly();
            }
            try {
                Files.deleteIfExists(staged);
            } catch (Throwable ignored) {
                // ignore
            }
            if (Files.isRegularFile(output) && Files.size(output) > 64) {
                Files.copy(output, cached, StandardCopyOption.REPLACE_EXISTING);
                Files.deleteIfExists(output);
                return cached;
            }
        } catch (Throwable t) {
            System.out.println("[mobtracker] avif convert failed: " + t);
        }
        return null;
    }

    private static BufferedImage decodeAny(Path file) {
        try {
            BufferedImage image = ImageIO.read(file.toFile());
            if (image != null) {
                return image;
            }
        } catch (Throwable ignored) {
            // fall through
        }
        Path converted = convertToPng(file);
        if (converted == null) {
            return null;
        }
        try {
            return ImageIO.read(converted.toFile());
        } catch (Throwable t) {
            return null;
        }
    }

    private static synchronized int[] sourceDim(String name) {
        if (name == null) {
            return null;
        }
        if (SRC_DIM.containsKey(name)) {
            return SRC_DIM.get(name);
        }
        try {
            Path file = directory().resolve(name);
            if (!Files.isRegularFile(file)) {
                return null;
            }
            BufferedImage image = decodeAny(file);
            if (image == null) {
                return null;
            }
            int w = image.getWidth();
            int h = image.getHeight();
            int[] px = new int[w * h];
            image.getRGB(0, 0, w, h, px, 0, w);
            SRC.put(name, px);
            int[] dim = new int[]{w, h};
            SRC_DIM.put(name, dim);
            return dim;
        } catch (Throwable t) {
            return null;
        }
    }

    // ---- config ----

    private static void ensureConfigLoaded() {
        if (configLoaded) {
            return;
        }
        configLoaded = true;
        try {
            Path file = configFile();
            if (!Files.isRegularFile(file)) {
                loadLegacySelection();
                return;
            }
            String text = Files.readString(file, StandardCharsets.UTF_8);

            // ---- 新结构：minimap / screen 两个对象 ----
            String minimap = objectOf(text, "minimap");
            String screen = objectOf(text, "screen");
            if (minimap != null) {
                readScope(minimap, SCOPE_MAP);
            } else {
                readScope(text, SCOPE_MAP);   // 旧版顶层字段
            }
            if (screen != null && screen.trim().startsWith("{")) {
                readScope(screen, SCOPE_SCREEN);
            }

            screenIndicator = text.contains("\"indicator\": true") || text.contains("\"indicator\":true");
            if (!text.contains("\"indicator\"")) {
                // 旧版用 screen 布尔值表示指示器
                screenIndicator = text.contains("\"screen\": true") || text.contains("\"screen\":true");
            }

            parseEdits(text);
        } catch (Throwable ignored) {
            // defaults
        }
    }

    /** 取出 "key": { ... } 的对象正文（含花括号）。 */
    private static String objectOf(String json, String key) {
        int at = json.indexOf("\"" + key + "\"");
        if (at < 0) {
            return null;
        }
        int open = json.indexOf('{', at);
        if (open < 0) {
            return null;
        }
        int depth = 0;
        for (int i = open; i < json.length(); i++) {
            char c = json.charAt(i);
            if (c == '{') {
                depth++;
            } else if (c == '}') {
                depth--;
                if (depth == 0) {
                    return json.substring(open, i + 1);
                }
            }
        }
        return null;
    }

    private static void readScope(String json, int scope) {
        if (json == null) {
            return;
        }
        String sel = jsonString(json, "selected");
        if (sel != null && !sel.isEmpty()) {
            if (scope == SCOPE_SCREEN) {
                selectedScreen = sel;
            } else {
                selected = sel;
            }
        }
        boolean en = json.contains("\"enabled\": true") || json.contains("\"enabled\":true");
        boolean sq = !(json.contains("\"square\": false") || json.contains("\"square\":false"));
        int size = jsonInt(json, "size", scope == SCOPE_SCREEN ? 18 : 12);
        boolean fo = json.contains("\"follow\": true") || json.contains("\"follow\":true");
        if (scope == SCOPE_SCREEN) {
            enabledScreen = en;
            squareScreen = sq;
            markerSizeScreen = size;
            followScreen = fo;
        } else {
            enabled = en;
            square = sq;
            markerSize = size;
            followMap = fo;
        }
    }

    private static void parseEdits(String json) {
        int start = json.indexOf("\"edits\"");
        if (start < 0) {
            return;
        }
        int open = json.indexOf('{', start);
        if (open < 0) {
            return;
        }
        int depth = 0;
        int end = open;
        for (int i = open; i < json.length(); i++) {
            char c = json.charAt(i);
            if (c == '{') {
                depth++;
            } else if (c == '}') {
                depth--;
                if (depth == 0) {
                    end = i;
                    break;
                }
            }
        }
        String body = json.substring(open + 1, Math.max(open + 1, end));
        int i = 0;
        while (i < body.length()) {
            int q1 = body.indexOf('"', i);
            if (q1 < 0) {
                break;
            }
            int q2 = body.indexOf('"', q1 + 1);
            if (q2 < 0) {
                break;
            }
            String name = body.substring(q1 + 1, q2);
            int objOpen = body.indexOf('{', q2);
            if (objOpen < 0) {
                break;
            }
            int objDepth = 0;
            int objEnd = objOpen;
            for (int j = objOpen; j < body.length(); j++) {
                char c = body.charAt(j);
                if (c == '{') {
                    objDepth++;
                } else if (c == '}') {
                    objDepth--;
                    if (objDepth == 0) {
                        objEnd = j;
                        break;
                    }
                }
            }
            String obj = body.substring(objOpen, objEnd + 1);
            EDITS.put(name, new Edit(
                    jsonInt(obj, "x", 0),
                    jsonInt(obj, "y", 0),
                    jsonInt(obj, "w", -1),
                    jsonInt(obj, "h", -1),
                    jsonFloat(obj, "rot", 0F),
                    obj.contains("\"fh\": true") || obj.contains("\"fh\":true"),
                    obj.contains("\"fv\": true") || obj.contains("\"fv\":true")));
            Edit parsed = EDITS.get(name);
            parsed.viewZoom = jsonFloat(obj, "vz", 1F);
            parsed.viewPanX = jsonFloat(obj, "vpx", 0F);
            parsed.viewPanY = jsonFloat(obj, "vpy", 0F);
            i = objEnd + 1;
        }
    }

    private static void loadLegacySelection() {
        try {
            Path legacy = directory().getParent().resolve("selected.txt");
            if (Files.isRegularFile(legacy)) {
                String text = Files.readString(legacy, StandardCharsets.UTF_8).trim();
                if (!text.isEmpty()) {
                    selected = text;
                }
            }
        } catch (Throwable ignored) {
            // ignore
        }
    }

    private static String jsonString(String json, String key) {
        String needle = "\"" + key + "\":";
        int index = json.indexOf(needle);
        if (index < 0) {
            return null;
        }
        int quote = json.indexOf('"', index + needle.length());
        if (quote < 0) {
            return null;
        }
        int end = json.indexOf('"', quote + 1);
        return end < 0 ? null : json.substring(quote + 1, end);
    }

    private static float jsonFloat(String json, String key, float fallback) {
        String needle = "\"" + key + "\":";
        int index = json.indexOf(needle);
        if (index < 0) {
            return fallback;
        }
        int i = index + needle.length();
        while (i < json.length() && (json.charAt(i) == ' ' || json.charAt(i) == '	')) {
            i++;
        }
        int start = i;
        while (i < json.length() && (Character.isDigit(json.charAt(i))
                || json.charAt(i) == '-' || json.charAt(i) == '.')) {
            i++;
        }
        try {
            return Float.parseFloat(json.substring(start, i));
        } catch (Throwable t) {
            return fallback;
        }
    }

    private static int jsonInt(String json, String key, int fallback) {
        String needle = "\"" + key + "\":";
        int index = json.indexOf(needle);
        if (index < 0) {
            return fallback;
        }
        int i = index + needle.length();
        while (i < json.length() && (json.charAt(i) == ' ' || json.charAt(i) == '\t')) {
            i++;
        }
        int start = i;
        while (i < json.length() && (Character.isDigit(json.charAt(i)) || json.charAt(i) == '-')) {
            i++;
        }
        try {
            return Integer.parseInt(json.substring(start, i));
        } catch (Throwable t) {
            return fallback;
        }
    }

    private static void saveConfig() {
        try {
            Path file = configFile();
            Files.createDirectories(file.getParent());
            StringBuilder sb = new StringBuilder();
            sb.append("{\n  \"version\": 2,\n  \"indicator\": ").append(screenIndicator)
              .append(",\n");
            sb.append("  \"minimap\": ").append(scopeJson(SCOPE_MAP)).append(",\n");
            sb.append("  \"screen\": ").append(scopeJson(SCOPE_SCREEN)).append(",\n");
            sb.append("  \"edits\": {");
            boolean first = true;
            for (Map.Entry<String, Edit> entry : EDITS.entrySet()) {
                if (!first) {
                    sb.append(", ");
                }
                first = false;
                Edit e = entry.getValue();
                sb.append('"').append(entry.getKey().replace("\\", "\\\\").replace("\"", "\\\"")).append("\": {")
                  .append("\"x\": ").append(e.x).append(", ")
                  .append("\"y\": ").append(e.y).append(", ")
                  .append("\"w\": ").append(e.w).append(", ")
                  .append("\"h\": ").append(e.h).append(", ")
                  .append("\"rot\": ").append(Math.round(e.rot * 10) / 10.0).append(", ")
                  .append("\"fh\": ").append(e.flipH).append(", ")
                  .append("\"fv\": ").append(e.flipV)
                  .append(", \"vz\": ").append(Math.round(e.viewZoom * 100) / 100.0)
                  .append(", \"vpx\": ").append(Math.round(e.viewPanX * 10) / 10.0)
                  .append(", \"vpy\": ").append(Math.round(e.viewPanY * 10) / 10.0).append('}');
            }
            sb.append("}\n}\n");
            Path tmp = file.resolveSibling("marker.json.tmp");
            Files.writeString(tmp, sb.toString(), StandardCharsets.UTF_8);
            Files.move(tmp, file, StandardCopyOption.REPLACE_EXISTING);
        } catch (Throwable ignored) {
            // harmless
        }
    }

    private static String scopeJson(int scope) {
        String sel = selected(scope);
        boolean en = enabled(scope);
        boolean sq = square(scope);
        int size = markerSize(scope);
        boolean fo = follow(scope);
        return "{\"enabled\": " + en + ", \"square\": " + sq + ", \"size\": " + size
                + ", \"follow\": " + fo
                + ", \"selected\": \"" + (sel == null ? "" : sel.replace("\\", "\\\\").replace("\"", "\\\"")) + "\"}";
    }

}
