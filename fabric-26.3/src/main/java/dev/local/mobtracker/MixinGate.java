package dev.local.mobtracker;

import org.spongepowered.asm.mixin.extensibility.IMixinConfigPlugin;

import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Set;

/**
 * Only applies the Xaero minimap mixin when the minimap is installed and the
 * exact render signature exists, so the mod keeps working without Xaero.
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
        System.out.println("[mobtracker] Xaero minimap mixin " + (allowed ? "enabled" : "disabled"));
    }

    private static boolean check() {
        try (InputStream in = MixinGate.class.getClassLoader().getResourceAsStream(TARGET_CLASS)) {
            if (in == null) {
                return false;
            }
            String text = new String(in.readAllBytes(), StandardCharsets.ISO_8859_1);
            return text.contains(DESCRIPTOR);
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
