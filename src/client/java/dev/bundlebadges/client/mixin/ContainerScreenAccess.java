package dev.bundlebadges.client.mixin;

import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.world.inventory.Slot;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;
import org.spongepowered.asm.mixin.gen.Invoker;

@Mixin(AbstractContainerScreen.class)
public interface ContainerScreenAccess {
    @Invoker("getHoveredSlot")
    Slot bundleBadges$getSlot(double x, double y);

    @Accessor("isQuickCrafting")
    boolean bundleBadges$isQuickCrafting();
}
