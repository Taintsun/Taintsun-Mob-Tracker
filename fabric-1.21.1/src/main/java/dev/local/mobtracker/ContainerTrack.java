package dev.local.mobtracker;

import dev.local.mobtracker.mixin.ContainerScreenAccessor;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

/**
 * Hover an item in any container and press the tracker key (default Alt) to open the
 * search screen pre-filled with that item. The key press is consumed.
 */
public final class ContainerTrack {

    private ContainerTrack() {
    }

    public static void register() {
        net.fabricmc.fabric.api.client.screen.v1.ScreenEvents.AFTER_INIT.register(
                (client, screen, scaledWidth, scaledHeight) -> {
                    if (!(screen instanceof AbstractContainerScreen<?> container)) {
                        return;
                    }
                    net.fabricmc.fabric.api.client.screen.v1.ScreenKeyboardEvents.allowKeyPress(screen)
                            .register((s, keyCode, scanCode, modifiers) ->
                                    handle(container, keyCode, scanCode));
                });
    }

    private static boolean handle(AbstractContainerScreen<?> container, int keyCode, int scanCode) {
        KeyMapping pick = MobTrackerClient.pickKey();
        boolean match = pick != null && pick.matches(keyCode, scanCode);
        if (!match) {
            return true;
        }
        Slot slot = slotUnderMouse(container);
        if (slot == null || !slot.hasItem()) {
            return true;
        }
        ItemStack stack = slot.getItem();
        Minecraft mc = Minecraft.getInstance();
        mc.setScreen(new TrackerScreen(stack.getHoverName().getString(), container));
        return false;
    }

    /**
     * Uses the accessor for the hovered slot; if the screen has not refreshed it yet,
     * hit-tests every slot with the current mouse position.
     */
    private static Slot slotUnderMouse(AbstractContainerScreen<?> screen) {
        if (!(screen instanceof ContainerScreenAccessor accessor)) {
            return null;
        }
        Slot hovered = accessor.mobtracker$hoveredSlot();
        if (hovered != null) {
            return hovered;
        }
        Minecraft mc = Minecraft.getInstance();
        double scaleX = (double) mc.getWindow().getGuiScaledWidth() / mc.getWindow().getScreenWidth();
        double scaleY = (double) mc.getWindow().getGuiScaledHeight() / mc.getWindow().getScreenHeight();
        double mouseX = mc.mouseHandler.xpos() * scaleX;
        double mouseY = mc.mouseHandler.ypos() * scaleY;
        int left = accessor.mobtracker$leftPos();
        int top = accessor.mobtracker$topPos();
        for (Slot slot : screen.getMenu().slots) {
            if (!slot.isActive()) {
                continue;
            }
            int x = left + slot.x;
            int y = top + slot.y;
            if (mouseX >= x && mouseX < x + 16 && mouseY >= y && mouseY < y + 16) {
                return slot;
            }
        }
        return null;
    }
}
