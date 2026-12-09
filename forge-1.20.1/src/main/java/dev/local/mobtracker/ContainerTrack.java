package dev.local.mobtracker;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ScreenEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.lang.reflect.Field;

/**
 * Hover an item in any container and press the tracker key (default Alt) to open the
 * search screen pre-filled with it. Forge 1.20.1 runs with SRG names, so the protected
 * screen fields are looked up by both the Mojang and the SRG name.
 */
@Mod.EventBusSubscriber(modid = MobTrackerForge.MOD_ID, value = Dist.CLIENT)
public final class ContainerTrack {
    private static final String[] HOVERED = {"hoveredSlot", "f_97734_"};
    private static final String[] LEFT = {"leftPos", "f_97735_"};
    private static final String[] TOP = {"topPos", "f_97736_"};

    private static Field hoveredField;
    private static Field leftField;
    private static Field topField;

    private ContainerTrack() {
    }

    @SubscribeEvent
    public static void onKeyPressed(ScreenEvent.KeyPressed.Pre event) {
        if (!(event.getScreen() instanceof AbstractContainerScreen<?> container)) {
            return;
        }
        var pick = MobTrackerForge.pickKey();
        boolean match = pick != null && pick.matches(event.getKeyCode(), event.getScanCode());
        if (!match) {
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

    private static Slot slotUnderMouse(AbstractContainerScreen<?> screen) {
        try {
            if (hoveredField == null) {
                hoveredField = findField(screen.getClass(), HOVERED);
                leftField = findField(screen.getClass(), LEFT);
                topField = findField(screen.getClass(), TOP);
            }
            if (hoveredField != null) {
                Object value = hoveredField.get(screen);
                if (value instanceof Slot slot) {
                    return slot;
                }
            }
            if (leftField == null || topField == null) {
                return null;
            }
            Minecraft mc = Minecraft.getInstance();
            double scaleX = (double) mc.getWindow().getGuiScaledWidth() / mc.getWindow().getScreenWidth();
            double scaleY = (double) mc.getWindow().getGuiScaledHeight() / mc.getWindow().getScreenHeight();
            double mouseX = mc.mouseHandler.xpos() * scaleX;
            double mouseY = mc.mouseHandler.ypos() * scaleY;
            int left = leftField.getInt(screen);
            int top = topField.getInt(screen);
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
        } catch (Throwable ignored) {
            // ignore
        }
        return null;
    }

    private static Field findField(Class<?> type, String[] names) {
        Class<?> current = type;
        while (current != null) {
            for (String name : names) {
                try {
                    Field field = current.getDeclaredField(name);
                    field.setAccessible(true);
                    return field;
                } catch (NoSuchFieldException ignored) {
                    // try next name
                }
            }
            current = current.getSuperclass();
        }
        return null;
    }
}
