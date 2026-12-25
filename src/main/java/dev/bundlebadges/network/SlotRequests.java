package dev.bundlebadges.network;

import java.util.Map;
import java.util.WeakHashMap;
import net.minecraft.network.HashedPatchMap;
import net.minecraft.network.HashedStack;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.HashOps;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

/**
 * Server-side checks for requests that modify one slot of the player's open menu, or the stack on its cursor.
 * Each feature numbers its requests independently on the client, so each keeps its own instance.
 */
final class SlotRequests {
    static final String STALE = "bundle_badges.error.stale";

    private final Map<ServerPlayer, Integer> lastRequest = new WeakHashMap<>();
    private final String unsupported;
    private final String invalid;

    SlotRequests(String unsupported, String invalid) {
        this.unsupported = unsupported;
        this.invalid = invalid;
    }

    /**
     * Returns an error translation key, or an empty string when the player may modify the slot and it still
     * holds the stack the client saw. The stack itself is not checked for eligibility.
     */
    String check(ServerPlayer player, int requestId, int containerId, int stateId, int slotId, HashedStack expected) {
        String error = checkMenu(player, requestId, containerId, stateId);
        if (!error.isEmpty()) {
            return error;
        }
        Slot slot = realSlot(player, slotId);
        if (slot == null || !slot.allowModification(player)) {
            return invalid;
        }
        return matches(player, expected, slot.getItem()) ? "" : STALE;
    }

    /** Like {@link #check}, for the stack on the cursor instead of a slot. */
    String checkCarried(ServerPlayer player, int requestId, int containerId, int stateId, HashedStack expected) {
        String error = checkMenu(player, requestId, containerId, stateId);
        if (!error.isEmpty()) {
            return error;
        }
        return matches(player, expected, player.containerMenu.getCarried()) ? "" : STALE;
    }

    /** Checks both the cursor stack and a modifiable slot against what the client saw under a single request id. */
    String checkCarriedAndSlot(ServerPlayer player, int requestId, int containerId, int stateId, int slotId,
                               HashedStack expectedCarried, HashedStack expectedTarget) {
        String error = checkMenu(player, requestId, containerId, stateId);
        if (!error.isEmpty()) {
            return error;
        }
        Slot slot = realSlot(player, slotId);
        if (slot == null || !slot.allowModification(player)) {
            return invalid;
        }
        return matches(player, expectedCarried, player.containerMenu.getCarried())
                && matches(player, expectedTarget, slot.getItem()) ? "" : STALE;
    }

    private String checkMenu(ServerPlayer player, int requestId, int containerId, int stateId) {
        Integer previous = lastRequest.get(player);
        if (requestId < 0 || previous != null && requestId <= previous) {
            return STALE;
        }
        lastRequest.put(player, requestId);
        if (player.isCreative() || player.isSpectator() || player.isDeadOrDying()) {
            return unsupported;
        }
        AbstractContainerMenu menu = player.containerMenu;
        if (menu.containerId != containerId || menu.getStateId() != stateId || !menu.stillValid(player)) {
            return STALE;
        }
        return "";
    }

    /** The active, non-fake slot of the player's open menu at {@code slotId}, or null. */
    static Slot realSlot(ServerPlayer player, int slotId) {
        AbstractContainerMenu menu = player.containerMenu;
        if (slotId < 0 || slotId >= menu.slots.size()) {
            return null;
        }
        Slot slot = menu.getSlot(slotId);
        return slot.isActive() && !slot.isFake() ? slot : null;
    }

    static boolean matches(ServerPlayer player, HashedStack expected, ItemStack actual) {
        var hashOps = player.registryAccess().createSerializationContext(HashOps.CRC32C_INSTANCE);
        HashedPatchMap.HashGenerator hasher = component -> component.encodeValue(hashOps).getOrThrow().asInt();
        return expected.matches(actual, hasher);
    }

    static void broadcastChanges(ServerPlayer player) {
        AbstractContainerMenu menu = player.containerMenu;
        player.resetLastActionTime();
        menu.broadcastChanges();
        if (menu != player.inventoryMenu) {
            player.inventoryMenu.broadcastChanges();
        }
    }
}
