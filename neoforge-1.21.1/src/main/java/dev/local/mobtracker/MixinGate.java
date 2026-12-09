package dev.local.mobtracker;

import org.spongepowered.asm.mixin.extensibility.IMixinConfigPlugin;

import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Set;

/**
 * Applies the Xaero mixin only when the minimap renderer really has the expected
 * render method. The check reads class bytes instead of loading classes, because
 * loading Xaero during mixin preparation preloads Minecraft classes and breaks
 * other mods' mixins.
 */
public class MixinGate implements IMixinConfigPlugin {
    private static final String TARGET_CLASS = "xaero/hud/minimap/module/MinimapRenderer.class";
    private static final String SESSION = "Lxaero/hud/minimap/module/MinimapSession;";
    private static final String CONTEXT = "Lxaero/hud/render/module/ModuleRenderContext;";
    private static final String GUI_NAMED = "Lnet/minecraft/client/gui/GuiGraphics;";
    private static final String GUI_INTERMEDIARY = "Lnet/minecraft/class_332;";

    private static boolean allowed;

    @Override
    public void onLoad(String mixinPackage) {
        allowed = check();
        System.out.println("[mobtracker] xaero minimap mixin " + (allowed ? "enabled" : "disabled"));
    }

    private static boolean check() {
        try (InputStream in = MixinGate.class.getClassLoader().getResourceAsStream(TARGET_CLASS)) {
            if (in == null) {
                return false;
            }
            byte[] data = in.readAllBytes();
            String pool = new String(data, StandardCharsets.ISO_8859_1);
            boolean gui = pool.contains(GUI_NAMED) || pool.contains(GUI_INTERMEDIARY);
            return pool.contains(SESSION) && pool.contains(CONTEXT) && gui;
        } catch (Throwable ignored) {
            return false;
        }
    }

    @Override
    public boolean shouldApplyMixin(String targetClassName, String mixinClassName) {
        // The container accessor targets a vanilla class and must always apply;
        // only the Xaero mixin depends on the signature check.
        if (mixinClassName.endsWith("ContainerScreenAccessor")) {
            return true;
        }
        return allowed;
    }

    @Override
    public void acceptTargets(Set<String> myTargets, Set<String> otherTargets) {
    }

    @Override
    public String getRefMapperConfig() {
        return null;
    }

    @Override
    public void preApply(String targetClassName, org.objectweb.asm.tree.ClassNode targetClass,
                         String mixinClassName, org.spongepowered.asm.mixin.extensibility.IMixinInfo mixinInfo) {
    }

    @Override
    public void postApply(String targetClassName, org.objectweb.asm.tree.ClassNode targetClass,
                          String mixinClassName, org.spongepowered.asm.mixin.extensibility.IMixinInfo mixinInfo) {
    }

    @Override
    public List<String> getMixins() {
        return null;
    }
}
