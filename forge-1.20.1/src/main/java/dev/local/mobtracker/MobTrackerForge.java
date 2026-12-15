package dev.local.mobtracker;

import com.mojang.blaze3d.platform.InputConstants;
import dev.local.mobtracker.MinimapMarker;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RegisterKeyMappingsEvent;
import net.minecraftforge.client.event.RenderGuiEvent;
import net.minecraftforge.client.event.ScreenEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** Forge entry point (1.20.1): keys, HUD arrow, container shortcut and map markers. */
@Mod(MobTrackerForge.MOD_ID)
public final class MobTrackerForge {
    public static final String MOD_ID = "mobtracker";
    private static final Logger LOG = LoggerFactory.getLogger(MOD_ID);
    private static final String CATEGORY = "key.categories.mobtracker";

    private static KeyMapping openKey;
    private static KeyMapping clearKey;
    private static KeyMapping pickKey;
    private static KeyMapping markerKey;

    public MobTrackerForge() {
        LOG.info("[mobtracker] forge 1.20.1 loaded");
        net.minecraftforge.common.MinecraftForge.EVENT_BUS.register(this);
    }

    public static KeyMapping pickKey() {
        return pickKey;
    }

    @Mod.EventBusSubscriber(modid = MOD_ID, bus = Mod.EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
    public static final class ModEvents {
        @SubscribeEvent
        public static void registerKeys(RegisterKeyMappingsEvent event) {
            openKey = new KeyMapping("key.mobtracker.search", InputConstants.Type.KEYSYM,
                    InputConstants.KEY_COMMA, CATEGORY);
            clearKey = new KeyMapping("key.mobtracker.stop", InputConstants.Type.KEYSYM,
                    InputConstants.KEY_PERIOD, CATEGORY);
            markerKey = new KeyMapping("key.mobtracker.markers", InputConstants.Type.KEYSYM,
                    InputConstants.KEY_LBRACKET, CATEGORY);
            pickKey = new KeyMapping("key.mobtracker.pick", InputConstants.Type.KEYSYM,
                    InputConstants.KEY_LALT, CATEGORY);
            event.register(openKey);
            event.register(clearKey);
            event.register(pickKey);
            event.register(markerKey);
        }
    }

    @SubscribeEvent
    public void clientTick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null) {
            return;
        }
        while (openKey != null && openKey.consumeClick()) {
            mc.setScreen(new TrackerScreen());
        }
        while (clearKey != null && clearKey.consumeClick()) {
            Tracker.clear();
        }
        while (markerKey != null && markerKey.consumeClick()) {
            mc.setScreen(new MarkerHubScreen());
        }
        Tracker.tick();
    }

    private static long lastDotLog;

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public void onRenderGui(RenderGuiEvent.Post event) {
        HudRenderer.renderHud(event.getGuiGraphics(), 1.0F);
    }

}
