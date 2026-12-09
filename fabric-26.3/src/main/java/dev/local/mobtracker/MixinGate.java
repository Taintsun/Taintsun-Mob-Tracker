package dev.local.mobtracker;

import org.spongepowered.asm.mixin.extensibility.IMixinConfigPlugin;

import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Set;

/**
 * Applies the Xaero mixin only when the exact render method exists. If Xaero is
 * missing or its internals changed, the mixin is skipped instead of failing the
 * class transformation (which crashed the game before).
 *
 * The check reads the target class bytes instead of loading the class: loading
 * Xaero classes during mixin preparation would preload Minecraft classes such as
 * LivingEntity and break other mods' mixins ("target was loaded too early").
 */
public class MixinGate implements IMixinConfigPlugin {
    private static final String TARGET_CLASS = "xaero/hud/minimap/module/MinimapRenderer.class";
    private static final String DESCRIPTOR =
            "Lxaero/hud/minimap/module/MinimapSession;Lxaero/hud/render/module/ModuleRenderContext;"
                    + "Lnet/minecraft/client/gui/GuiGraphicsExtractor;F)V";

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
            String constantPool = new String(data, StandardCharsets.ISO_8859_1);
            return constantPool.contains(DESCRIPTOR);
        } catch (Throwable ignored) {
            return false;
        }
    }

    public static boolean isAllowed() {
        return allowed;
    }

    @Override
    public boolean shouldApplyMixin(String targetClassName, String mixinClassName) {
        return allowed;
    }

    @Override
    public void acceptTargets(Set<String> myTargets, Set<String> otherTargets) {
    }

    @Override
    public List<String> getMixins() {
        return null;
    }
}
