package dev.bundlebadges.compat;

import dev.bundlebadges.BundleBadges;
import java.lang.reflect.Method;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.function.Predicate;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.Slot;

/**
 * Recognizes Traveler's Backpack storage slots. They share one placeholder container with the backpack's tool and
 * upgrade slots, so they are told apart by slot type. The mod is accessed reflectively so that it is not needed to
 * build or run Bundle Badges.
 */
public final class TravelersBackpackCompat {
    private static final String INVENTORY_PACKAGE = "com.tiviacz.travelersbackpack.inventory.";

    private static Api api;
    private static boolean unavailable;

    private TravelersBackpackCompat() {
    }

    /**
     * Matches the other storage slots of the backpack when {@code bundleSlot} is one of them, leaving out slots the
     * player marked as unsortable in the backpack settings. Empty otherwise, including when the mod cannot be read,
     * since gathering would then risk taking from slots the player wants left alone.
     */
    public static Optional<Predicate<Slot>> storageSources(AbstractContainerMenu menu, Slot bundleSlot) {
        Api loaded = api();
        if (loaded == null || !loaded.menu().isInstance(menu) || !loaded.storageSlot().isInstance(bundleSlot)) {
            return Optional.empty();
        }
        try {
            Object wrapper = loaded.wrapper().invoke(menu);
            Set<?> unsortable = new HashSet<>((List<?>) loaded.unsortableSlots().invoke(wrapper));
            return Optional.of(slot -> loaded.storageSlot().isInstance(slot)
                    && !unsortable.contains(slot.getContainerSlot()));
        } catch (ReflectiveOperationException | RuntimeException exception) {
            disable(exception);
            return Optional.empty();
        }
    }

    private static Api api() {
        if (api != null || unavailable) {
            return api;
        }
        if (!FabricLoader.getInstance().isModLoaded("travelersbackpack")) {
            unavailable = true;
            return null;
        }
        try {
            Class<?> menu = Class.forName(INVENTORY_PACKAGE + "menu.AbstractBackpackMenu");
            Class<?> wrapper = Class.forName(INVENTORY_PACKAGE + "BackpackWrapper");
            api = new Api(menu, Class.forName(INVENTORY_PACKAGE + "menu.slot.BackpackSlotItemHandler"),
                    menu.getMethod("getWrapper"), wrapper.getMethod("getUnsortableSlots"));
        } catch (ReflectiveOperationException | RuntimeException exception) {
            disable(exception);
        }
        return api;
    }

    private static void disable(Exception exception) {
        api = null;
        unavailable = true;
        BundleBadges.LOGGER.warn("Cannot read Traveler's Backpack slots; gathering inside backpacks is disabled", exception);
    }

    private record Api(Class<?> menu, Class<?> storageSlot, Method wrapper, Method unsortableSlots) {
    }
}
