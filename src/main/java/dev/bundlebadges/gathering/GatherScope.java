package dev.bundlebadges.gathering;

import dev.bundlebadges.compat.TravelersBackpackCompat;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.function.Predicate;
import net.minecraft.world.Container;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.inventory.DispenserMenu;
import net.minecraft.world.inventory.HopperMenu;
import net.minecraft.world.inventory.ShulkerBoxMenu;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

/**
 * Container scope for gathering and dumping. The anchor is the slot holding the bundle, or the hovered slot
 * when the bundle is on the cursor.
 */
public final class GatherScope {
    private GatherScope() {
    }

    /**
     * The first player inventory index to draw from, up to the end of the main inventory. An anchor in the hotbar
     * also draws from the hotbar; an anchor in the main inventory leaves the hotbar alone. Other indices are
     * unsupported.
     */
    public static OptionalInt firstInventorySource(int anchorIndex) {
        if (Inventory.isHotbarSlot(anchorIndex)) {
            return OptionalInt.of(0);
        }
        if (anchorIndex >= Inventory.SELECTION_SIZE && anchorIndex < Inventory.INVENTORY_SIZE) {
            return OptionalInt.of(Inventory.SELECTION_SIZE);
        }
        return OptionalInt.empty();
    }

    /** Marks the given player inventory indices, one bit per index. Indices outside the mask are ignored. */
    public static long lockMask(Iterable<Integer> inventoryIndices) {
        long mask = 0;
        for (int index : inventoryIndices) {
            if (index >= 0 && index < Long.SIZE) {
                mask |= 1L << index;
            }
        }
        return mask;
    }

    public static boolean isLocked(long lockMask, int inventoryIndex) {
        return inventoryIndex >= 0 && inventoryIndex < Long.SIZE && (lockMask >>> inventoryIndex & 1) != 0;
    }

    public static boolean supports(AbstractContainerMenu menu, Slot anchor, Player player) {
        return scope(menu, anchor, player.getInventory()).isPresent();
    }

    /**
     * The source slots in the order to take from: partial stacks before full ones, each from the end of the container
     * towards its start. The anchor itself is included, while player inventory slots marked in {@code lockMask} are
     * not. Empty when gathering is not supported for the anchor.
     */
    public static Optional<List<Slot>> sources(AbstractContainerMenu menu, Slot anchor, Player player, long lockMask) {
        return sources(menu, anchor, player.getInventory(), slot -> slot.mayPickup(player), lockMask);
    }

    static Optional<List<Slot>> sources(AbstractContainerMenu menu, Slot anchor, Container playerInventory,
                                        Predicate<Slot> canPickup, long lockMask) {
        return accessibleSlots(menu, anchor, playerInventory, canPickup, lockMask).map(slots -> {
            List<Slot> partial = new ArrayList<>();
            List<Slot> full = new ArrayList<>();
            for (Slot slot : slots) {
                ItemStack item = slot.getItem();
                if (!item.isEmpty()) {
                    (item.getCount() < item.getMaxStackSize() ? partial : full).add(slot);
                }
            }
            Comparator<Slot> fromEnd = Comparator.comparingInt(Slot::getContainerSlot).reversed();
            partial.sort(fromEnd);
            full.sort(fromEnd);
            partial.addAll(full);
            return partial;
        });
    }

    /** Slots in menu order, including empty slots. Placement rules depend on the item being dumped. */
    public static Optional<List<Slot>> destinations(AbstractContainerMenu menu, Slot anchor, Player player,
                                                     long lockMask, Slot bundleSlot) {
        return destinations(menu, anchor, player.getInventory(), slot -> slot.mayPickup(player), lockMask, bundleSlot);
    }

    static Optional<List<Slot>> destinations(AbstractContainerMenu menu, Slot anchor, Container playerInventory,
                                             Predicate<Slot> canPickup, long lockMask, Slot bundleSlot) {
        return accessibleSlots(menu, anchor, playerInventory, canPickup, lockMask).map(slots -> slots.stream()
                .filter(slot -> bundleSlot == null || slot.container != bundleSlot.container
                        || slot.getContainerSlot() != bundleSlot.getContainerSlot())
                .toList());
    }

    private static Optional<List<Slot>> accessibleSlots(AbstractContainerMenu menu, Slot anchor,
                                                        Container playerInventory, Predicate<Slot> canPickup,
                                                        long lockMask) {
        Optional<Predicate<Slot>> scope = scope(menu, anchor, playerInventory);
        if (scope.isEmpty()) {
            return Optional.empty();
        }
        List<Slot> slots = new ArrayList<>();
        for (Slot slot : menu.slots) {
            if (!scope.get().test(slot) || !slot.isActive() || slot.isFake() || !canPickup.test(slot)
                    || slot.container == playerInventory && isLocked(lockMask, slot.getContainerSlot())) {
                continue;
            }
            slots.add(slot);
        }
        return Optional.of(slots);
    }

    private static Optional<Predicate<Slot>> scope(AbstractContainerMenu menu, Slot anchor, Container playerInventory) {
        Container container = anchor.container;
        if (container == playerInventory) {
            OptionalInt first = firstInventorySource(anchor.getContainerSlot());
            if (first.isEmpty()) {
                return Optional.empty();
            }
            int firstIndex = first.getAsInt();
            return Optional.of(slot -> slot.container == container && slot.getContainerSlot() >= firstIndex
                    && slot.getContainerSlot() < Inventory.INVENTORY_SIZE);
        }
        if (isStorageMenu(menu)) {
            return Optional.of(slot -> slot.container == container);
        }
        return TravelersBackpackCompat.storageScope(menu, anchor);
    }

    private static boolean isStorageMenu(AbstractContainerMenu menu) {
        return menu instanceof ChestMenu || menu instanceof ShulkerBoxMenu || menu instanceof HopperMenu
                || menu instanceof DispenserMenu;
    }
}
