package dev.local.mobtracker;

import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

import java.lang.reflect.Field;

/**
 * Hover an item in any container and press the tracker key (default Alt) to start
 * tracking the mob that drops it. The key press is consumed so it does nothing else.
 */
public final class ContainerTrack {
    private static Field hoveredSlotField;

    private ContainerTrack() {
    }

    public static void register() {
        net.fabricmc.fabric.api.client.screen.v1.ScreenEvents.AFTER_INIT.register(
                (client, screen, scaledWidth, scaledHeight) -> {
                    if (!(screen instanceof AbstractContainerScreen<?> container)) {
                        return;
                    }
                    net.fabricmc.fabric.api.client.screen.v1.ScreenKeyboardEvents.allowKeyPress(screen)
                            .register((s, event) -> handle(container, event));
                });
    }

    private static boolean handle(AbstractContainerScreen<?> container, KeyEvent event) {
        KeyMapping pick = MobTrackerClient.pickKey();
        if (pick == null || !pick.matches(event)) {
            return true;
        }
        Slot slot = hoveredSlot(container);
        if (slot == null || !slot.hasItem()) {
            return true;
        }
        ItemStack stack = slot.getItem();
        Minecraft mc = Minecraft.getInstance();
        mc.setScreenAndShow(new TrackerScreen(stack.getHoverName().getString(), container));
        return false;
    }

    private static Slot hoveredSlot(AbstractContainerScreen<?> screen) {
        try {
            if (hoveredSlotField == null) {
                Class<?> type = screen.getClass();
                while (type != null && hoveredSlotField == null) {
                    try {
                        Field field = type.getDeclaredField("hoveredSlot");
                        field.setAccessible(true);
                        hoveredSlotField = field;
                    } catch (NoSuchFieldException ignored) {
                        type = type.getSuperclass();
                    }
                }
            }
            if (hoveredSlotField == null) {
                return null;
            }
            Object value = hoveredSlotField.get(screen);
            return value instanceof Slot slot ? slot : null;
        } catch (Throwable t) {
            return null;
        }
    }
}
