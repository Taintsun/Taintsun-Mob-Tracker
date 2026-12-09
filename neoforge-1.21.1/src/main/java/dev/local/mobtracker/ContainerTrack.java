package dev.local.mobtracker;

import dev.local.mobtracker.mixin.ContainerScreenAccessor;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.client.event.ScreenEvent;

/**
 * Hover an item in any container and press the tracker key (default Alt) to open the
 * search screen pre-filled with that item. The key press is consumed.
 */
public final class ContainerTrack {
    private ContainerTrack() {
    }

    @SubscribeEvent
    public static void onKeyPressed(ScreenEvent.KeyPressed.Pre event) {
        if (!(event.getScreen() instanceof AbstractContainerScreen<?> container)) {
            return;
        }
        if (!MobTrackerNeoForge.pickKey().matches(event.getKeyCode(), event.getScanCode())) {
            return;
        }
        Slot slot = slotUnderMouse(container);
        if (slot == null || !slot.hasItem()) {
            return;
        }
        ItemStack stack = slot.getItem();
        Minecraft.getInstance().setScreen(new TrackerScreen(stack.getHoverName().getString(), container));
        event.setCanceled(true);
    }

    /** Uses the accessor for the hovered slot; if stale, hit-tests slots with the mouse position. */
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
