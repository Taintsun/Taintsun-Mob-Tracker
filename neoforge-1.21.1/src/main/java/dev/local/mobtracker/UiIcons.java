package dev.local.mobtracker;

import com.mojang.blaze3d.platform.NativeImage;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.ResourceLocation;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.InputStream;

/** 16x16 icon atlas used by the picker/hub buttons. */
public final class UiIcons {
    public static final int ASPECT = 2;
    public static final int PENCIL = 3;
    public static final int FOLDER = 4;
    public static final int CHECK = 5;
    public static final int FLAG = 7;
    public static final int MODE = 8;
    public static final int GEAR = 9;
    public static final int FEEDBACK = 10;

    private static final int SIZE = 16;
    private static final int ATLAS_W = SIZE * 11;
    private static final int ATLAS_H = SIZE;
    private static ResourceLocation id;
    private static boolean failed;

    private UiIcons() {
    }

    private static void load() {
        if (id != null || failed) {
            return;
        }
        try (InputStream in = UiIcons.class.getResourceAsStream("/assets/mobtracker/textures/gui/icons.png")) {
            if (in == null) {
                failed = true;
                return;
            }
            BufferedImage decoded = ImageIO.read(in);
            if (decoded == null) {
                failed = true;
                return;
            }
            NativeImage image = new NativeImage(decoded.getWidth(), decoded.getHeight(), false);
            for (int y = 0; y < decoded.getHeight(); y++) {
                for (int x = 0; x < decoded.getWidth(); x++) {
                    image.setPixelRGBA(x, y, decoded.getRGB(x, y));
                }
            }
            ResourceLocation tex = ResourceLocation.fromNamespaceAndPath("mobtracker", "gui/icons");
            DynamicTexture texture = new DynamicTexture(image);
            Minecraft.getInstance().getTextureManager().register(tex, texture);
            texture.upload();
            id = tex;
        } catch (Throwable t) {
            failed = true;
        }
    }

    /** Draws one 16px icon centred on (cx, cy). */
    public static void draw(GuiGraphics g, int index, int cx, int cy) {
        draw(g, index, cx, cy, 0xFFFFFFFF);
    }

    /** Draws one 16px icon tinted by {@code color}. */
    public static void draw(GuiGraphics g, int index, int cx, int cy, int color) {
        load();
        if (id == null) {
            return;
        }
        int u = index * SIZE;
        float a = ((color >>> 24) & 0xFF) / 255.0F;
        float r = ((color >>> 16) & 0xFF) / 255.0F;
        float gg = ((color >>> 8) & 0xFF) / 255.0F;
        float b = (color & 0xFF) / 255.0F;
        g.setColor(r, gg, b, a);
        g.blit(id, cx - SIZE / 2, cy - SIZE / 2, SIZE, SIZE,
                (float) u, 0.0F, SIZE, SIZE, ATLAS_W, ATLAS_H);
        g.setColor(1.0F, 1.0F, 1.0F, 1.0F);
    }
}
