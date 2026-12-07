package dev.bundlebadges.client;

import dev.bundlebadges.client.mixin.ContainerScreenAccess;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.inventory.CreativeModeInventoryScreen;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.Slot;

/** A real menu slot under the cursor while a survival or adventure player has a container screen open. */
record HoveredSlot(AbstractContainerScreen<?> screen, Slot slot, int slotId) {
    static HoveredSlot find(Minecraft client) {
        AbstractContainerScreen<?> screen = activeScreen(client);
        if (screen == null) {
            return null;
        }
        Slot slot = ((ContainerScreenAccess) screen).bundleBadges$getSlot(
                client.mouseHandler.getScaledXPos(client.getWindow()),
                client.mouseHandler.getScaledYPos(client.getWindow()));
        if (slot == null || !slot.isActive() || slot.isFake()) {
            return null;
        }
        int slotId = screen.getMenu().slots.indexOf(slot);
        return slotId < 0 ? null : new HoveredSlot(screen, slot, slotId);
    }

    /** The container screen a survival or adventure player can act in, or null. */
    static AbstractContainerScreen<?> activeScreen(Minecraft client) {
        var player = client.player;
        if (client.getConnection() == null || player == null || player.isCreative() || player.isSpectator()
                || player.isDeadOrDying() || client.gui.overlay() != null) {
            return null;
        }
        if (!(client.gui.screen() instanceof AbstractContainerScreen<?> screen)
                || screen instanceof CreativeModeInventoryScreen
                || ((ContainerScreenAccess) screen).bundleBadges$isQuickCrafting()) {
            return null;
        }
        return screen;
    }

    AbstractContainerMenu menu() {
        return screen.getMenu();
    }
}
