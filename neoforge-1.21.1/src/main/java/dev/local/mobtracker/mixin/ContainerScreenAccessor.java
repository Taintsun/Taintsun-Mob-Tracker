package dev.local.mobtracker.mixin;

import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.world.inventory.Slot;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/**
 * Exposes the container screen's hovered slot and GUI origin. Reflection cannot be
 * used for these in production because Minecraft classes are intermediary-mapped at
 * runtime, while string literals are not remapped by Loom.
 */
@Mixin(AbstractContainerScreen.class)
public interface ContainerScreenAccessor {
    @Accessor("hoveredSlot")
    Slot mobtracker$hoveredSlot();

    @Accessor("leftPos")
    int mobtracker$leftPos();

    @Accessor("topPos")
    int mobtracker$topPos();
}
