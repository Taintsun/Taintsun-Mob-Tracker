package dev.local.mobtracker.mixin;

import dev.local.mobtracker.MinimapMarker;
import net.minecraft.client.gui.GuiGraphics;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import xaero.hud.minimap.module.MinimapSession;
import xaero.hud.render.module.ModuleRenderContext;

/**
 * Draws the tracker dot right after Xaero finishes the minimap, using Xaero's own
 * render context (x/y/w/h), so no config-file guessing is needed.
 */
@Pseudo
@Mixin(targets = "xaero.hud.minimap.module.MinimapRenderer", remap = false)
public class XaeroMinimapRenderMixin {
    @Inject(method = "render(Lxaero/hud/minimap/module/MinimapSession;Lxaero/hud/render/module/ModuleRenderContext;Lnet/minecraft/client/gui/GuiGraphics;F)V",
            at = @At("TAIL"), require = 0, remap = false)
    private void mobtracker$afterMinimap(MinimapSession session, ModuleRenderContext context,
                                         GuiGraphics graphics, float partial, CallbackInfo ci) {
        if (context == null || graphics == null) {
            return;
        }
        MinimapMarker.draw(graphics, context.x, context.y, context.w, context.h);
    }
}
