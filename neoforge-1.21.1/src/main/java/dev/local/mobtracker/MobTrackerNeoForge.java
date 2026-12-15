package dev.local.mobtracker;

import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RegisterGuiLayersEvent;
import net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent;
import net.neoforged.neoforge.common.NeoForge;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** NeoForge entry point (1.21.1): keys, HUD arrow, container shortcut and map markers. */
@Mod(MobTrackerNeoForge.MOD_ID)
public final class MobTrackerNeoForge {
    public static final String MOD_ID = "mobtracker";
    private static final Logger LOG = LoggerFactory.getLogger(MOD_ID);
    private static final String CATEGORY = "key.categories.mobtracker";

    private static KeyMapping openKey;
    private static KeyMapping clearKey;
    private static KeyMapping pickKey;
    private static KeyMapping markerKey;

    public MobTrackerNeoForge(IEventBus modBus, ModContainer container) {
        modBus.addListener(MobTrackerNeoForge::registerKeys);
        modBus.addListener(MobTrackerNeoForge::registerGuiLayers);
        NeoForge.EVENT_BUS.register(MobTrackerNeoForge.class);
        NeoForge.EVENT_BUS.register(ContainerTrack.class);
        WorldMapMarker.register();
        LOG.info("[mobtracker] neoforge 1.21.1 loaded");
    }

    private static void registerKeys(RegisterKeyMappingsEvent event) {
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

    private static void registerGuiLayers(RegisterGuiLayersEvent event) {
        event.registerAboveAll(
                ResourceLocation.fromNamespaceAndPath(MOD_ID, "hud"),
                (GuiGraphics graphics, net.minecraft.client.DeltaTracker delta) ->
                        HudRenderer.renderHud(graphics, delta.getGameTimeDeltaPartialTick(true)));
    }

    public static KeyMapping pickKey() {
        return pickKey;
    }

    @SubscribeEvent
    public static void clientTick(ClientTickEvent.Post event) {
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
}
