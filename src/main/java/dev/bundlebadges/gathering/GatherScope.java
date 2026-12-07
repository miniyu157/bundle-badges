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

/** Which slots gathering draws from, based on where the bundle sits. */
public final class GatherScope {
    private GatherScope() {
    }

    /**
     * The first player inventory index to draw from, up to the end of the main inventory. A bundle in the hotbar also
     * draws from the hotbar; a bundle in the main inventory leaves the hotbar alone. Other indices are unsupported.
     */
    public static OptionalInt firstInventorySource(int bundleIndex) {
        if (Inventory.isHotbarSlot(bundleIndex)) {
            return OptionalInt.of(0);
        }
        if (bundleIndex >= Inventory.SELECTION_SIZE && bundleIndex < Inventory.INVENTORY_SIZE) {
            return OptionalInt.of(Inventory.SELECTION_SIZE);
        }
        return OptionalInt.empty();
    }

    /**
     * The source slots in the order to take from: partial stacks before full ones, each from the end of the container
     * towards its start. Empty when gathering is not supported for the bundle's slot.
     */
    public static Optional<List<Slot>> sources(AbstractContainerMenu menu, Slot bundleSlot, Player player) {
        Optional<Predicate<Slot>> scope = scope(menu, bundleSlot, player);
        if (scope.isEmpty()) {
            return Optional.empty();
        }
        List<Slot> partial = new ArrayList<>();
        List<Slot> full = new ArrayList<>();
        for (Slot slot : menu.slots) {
            if (slot == bundleSlot || !scope.get().test(slot) || !slot.isActive() || slot.isFake()
                    || !slot.mayPickup(player)) {
                continue;
            }
            ItemStack item = slot.getItem();
            if (!item.isEmpty()) {
                (item.getCount() < item.getMaxStackSize() ? partial : full).add(slot);
            }
        }
        Comparator<Slot> fromEnd = Comparator.comparingInt(Slot::getContainerSlot).reversed();
        partial.sort(fromEnd);
        full.sort(fromEnd);
        partial.addAll(full);
        return Optional.of(partial);
    }

    private static Optional<Predicate<Slot>> scope(AbstractContainerMenu menu, Slot bundleSlot, Player player) {
        Container container = bundleSlot.container;
        if (container == player.getInventory()) {
            OptionalInt first = firstInventorySource(bundleSlot.getContainerSlot());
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
        return TravelersBackpackCompat.storageSources(menu, bundleSlot);
    }

    private static boolean isStorageMenu(AbstractContainerMenu menu) {
        return menu instanceof ChestMenu || menu instanceof ShulkerBoxMenu || menu instanceof HopperMenu
                || menu instanceof DispenserMenu;
    }
}
