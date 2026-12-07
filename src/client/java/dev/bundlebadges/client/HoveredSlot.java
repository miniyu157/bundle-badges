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
        var player = client.player;
        if (client.getConnection() == null || player == null || player.isCreative() || player.isSpectator()
                || player.isDeadOrDying() || client.gui.overlay() != null) {
            return null;
        }
        if (!(client.gui.screen() instanceof AbstractContainerScreen<?> screen)
                || screen instanceof CreativeModeInventoryScreen) {
            return null;
        }
        ContainerScreenAccess access = (ContainerScreenAccess) screen;
        if (access.bundleBadges$isQuickCrafting()) {
            return null;
        }
        Slot slot = access.bundleBadges$getSlot(client.mouseHandler.getScaledXPos(client.getWindow()),
                client.mouseHandler.getScaledYPos(client.getWindow()));
        if (slot == null || !slot.isActive() || slot.isFake()) {
            return null;
        }
        int slotId = screen.getMenu().slots.indexOf(slot);
        return slotId < 0 ? null : new HoveredSlot(screen, slot, slotId);
    }

    AbstractContainerMenu menu() {
        return screen.getMenu();
    }
}
