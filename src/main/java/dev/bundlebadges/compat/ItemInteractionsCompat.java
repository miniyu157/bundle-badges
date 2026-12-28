package dev.bundlebadges.compat;

import dev.bundlebadges.BundleBadges;
import java.lang.reflect.Method;
import java.util.Optional;
import java.util.function.Predicate;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import org.apache.commons.lang3.math.Fraction;

/**
 * Reads bundle capacity and storage eligibility from Item Interactions (used by Metal Bundles and Easy Shulker
 * Boxes). The API is accessed reflectively so that neither mod is needed to build or run Bundle Badges.
 */
public final class ItemInteractionsCompat {
    private static final String STORAGE_PACKAGE = "fuzs.iteminteractions.common.api.v2.world.item.storage.";

    private static BundleApi bundleApi;
    private static boolean bundleUnavailable;
    private static StorageApi storageApi;
    private static boolean storageUnavailable;

    public enum StorageKind {
        CONTAINER,
        ENDER_CHEST
    }

    public record StorageInfo(StorageKind kind, int capacity, Predicate<ItemStack> mayPlace) {
    }

    private ItemInteractionsCompat() {
    }

    /**
     * The weight {@code bundle} can hold. Without Item Interactions, or when its API cannot be read, vanilla's capacity
     * is used, which can only leave a larger bundle underfilled.
     */
    public static Fraction maxBundleWeight(ItemStack bundle) {
        BundleApi loaded = bundleApi();
        if (loaded == null) {
            return Fraction.ONE;
        }
        try {
            Object storage = loaded.storage().invoke(loaded.ofItem().invoke(null, bundle));
            if (loaded.bundleStorage().isInstance(storage)) {
                return (Fraction) loaded.maxWeight().invoke(storage, bundle);
            }
        } catch (ReflectiveOperationException | RuntimeException exception) {
            disableBundle(exception);
        }
        return Fraction.ONE;
    }

    /**
     * Returns the storage metadata when {@code stack} is a modifiable, non-empty Item Interactions container
     * or ender chest item for {@code player}.
     */
    public static Optional<StorageInfo> storage(ItemStack stack, Player player) {
        return storage(stack, player, false);
    }

    /**
     * Returns the storage metadata when {@code stack} is a modifiable Item Interactions container or ender chest item
     * for {@code player}, optionally allowing empty storages.
     */
    public static Optional<StorageInfo> storage(ItemStack stack, Player player, boolean allowEmpty) {
        StorageApi loaded = storageApi();
        if (loaded == null || stack.isEmpty() || player == null) {
            return Optional.empty();
        }
        try {
            Object holder = loaded.ofItem().invoke(null, stack);
            Object storage = loaded.storage().invoke(holder);
            boolean isContainer = loaded.containerStorage().isInstance(storage);
            boolean isEnderChest = loaded.enderChestStorage().isInstance(storage);
            if (!isContainer && !isEnderChest) {
                return Optional.empty();
            }
            if (!(boolean) loaded.allowModification().invoke(holder, stack, player)
                    || !allowEmpty && !(boolean) loaded.hasContents().invoke(holder, stack, player)) {
                return Optional.empty();
            }
            Predicate<ItemStack> mayPlace = candidate -> canPlace(loaded, storage, candidate);
            if (isContainer) {
                int size = (int) loaded.getInventorySize().invoke(storage);
                return size > 0 ? Optional.of(new StorageInfo(StorageKind.CONTAINER, size, mayPlace)) : Optional.empty();
            }
            int size = player.getEnderChestInventory().getContainerSize();
            return size > 0 ? Optional.of(new StorageInfo(StorageKind.ENDER_CHEST, size, mayPlace)) : Optional.empty();
        } catch (ReflectiveOperationException | RuntimeException exception) {
            disableStorage(exception);
            return Optional.empty();
        }
    }

    private static boolean canPlace(StorageApi loaded, Object storage, ItemStack candidate) {
        if (candidate.isEmpty()) {
            return false;
        }
        try {
            return (boolean) loaded.mayPlace().invoke(storage, candidate);
        } catch (ReflectiveOperationException | RuntimeException exception) {
            disableStorage(exception);
            return false;
        }
    }

    /** Resets Item Interactions' selected slot index for container and ender chest items. */
    public static void clearSelectedItem(ItemStack stack, Player player) {
        StorageApi loaded = storageApi();
        if (loaded == null || stack.isEmpty() || player == null) {
            return;
        }
        try {
            Object holder = loaded.ofItem().invoke(null, stack);
            Object storage = loaded.storage().invoke(holder);
            if (loaded.containerStorage().isInstance(storage) || loaded.enderChestStorage().isInstance(storage)) {
                loaded.toggleSelectedItem().invoke(storage, stack, player, -1, false);
            }
        } catch (ReflectiveOperationException | RuntimeException exception) {
            disableStorage(exception);
        }
    }

    /** Broadcasts Item Interactions' ender chest contents to the client after server-side changes. */
    public static void broadcastChanges(ItemStack stack, Player player) {
        StorageApi loaded = storageApi();
        if (loaded == null || stack.isEmpty() || player == null) {
            return;
        }
        try {
            Object holder = loaded.ofItem().invoke(null, stack);
            Object storage = loaded.storage().invoke(holder);
            if (loaded.enderChestStorage().isInstance(storage)) {
                loaded.broadcastChangesOnContainerMenu().invoke(storage, stack, player);
            }
        } catch (ReflectiveOperationException | RuntimeException exception) {
            disableStorage(exception);
        }
    }

    private static BundleApi bundleApi() {
        if (bundleApi != null || bundleUnavailable) {
            return bundleApi;
        }
        if (!FabricLoader.getInstance().isModLoaded("iteminteractions")) {
            bundleUnavailable = true;
            return null;
        }
        try {
            Class<?> holder = Class.forName(STORAGE_PACKAGE + "ItemStorageHolder");
            Class<?> bundleStorage = Class.forName(STORAGE_PACKAGE + "BundleContentsStorage");
            bundleApi = new BundleApi(holder.getMethod("ofItem", ItemStack.class), holder.getMethod("storage"),
                    bundleStorage, bundleStorage.getMethod("getMaxWeight", ItemStack.class));
        } catch (ReflectiveOperationException | RuntimeException exception) {
            disableBundle(exception);
        }
        return bundleApi;
    }

    private static StorageApi storageApi() {
        if (storageApi != null || storageUnavailable) {
            return storageApi;
        }
        if (!FabricLoader.getInstance().isModLoaded("iteminteractions")) {
            storageUnavailable = true;
            return null;
        }
        try {
            Class<?> holder = Class.forName(STORAGE_PACKAGE + "ItemStorageHolder");
            Class<?> itemStorage = Class.forName(STORAGE_PACKAGE + "ItemStorage");
            Class<?> containerItemStorage = Class.forName(STORAGE_PACKAGE + "ContainerItemStorage");
            Class<?> containerStorage = Class.forName(STORAGE_PACKAGE + "ContainerStorage");
            Class<?> enderChestStorage = Class.forName(STORAGE_PACKAGE + "EnderChestStorage");
            storageApi = new StorageApi(
                    holder.getMethod("ofItem", ItemStack.class),
                    holder.getMethod("storage"),
                    holder.getMethod("allowModification", ItemStack.class, Player.class),
                    holder.getMethod("hasContents", ItemStack.class, Player.class),
                    itemStorage.getMethod("mayPlace", ItemStack.class),
                    itemStorage.getMethod("toggleSelectedItem", ItemStack.class, Player.class, int.class, boolean.class),
                    containerItemStorage.getMethod("broadcastChangesOnContainerMenu", ItemStack.class, Player.class),
                    containerStorage,
                    containerStorage.getMethod("getInventorySize"),
                    enderChestStorage);
        } catch (ReflectiveOperationException | RuntimeException exception) {
            disableStorage(exception);
        }
        return storageApi;
    }

    private static void disableBundle(Exception exception) {
        bundleApi = null;
        bundleUnavailable = true;
        BundleBadges.LOGGER.warn("Cannot read bundle capacity from Item Interactions; using vanilla capacity", exception);
    }

    private static void disableStorage(Exception exception) {
        storageApi = null;
        storageUnavailable = true;
        BundleBadges.LOGGER.warn("Cannot access storage items from Item Interactions; disabling storage actions", exception);
    }

    private record BundleApi(Method ofItem, Method storage, Class<?> bundleStorage, Method maxWeight) {
    }

    private record StorageApi(Method ofItem, Method storage, Method allowModification, Method hasContents,
                              Method mayPlace, Method toggleSelectedItem, Method broadcastChangesOnContainerMenu,
                              Class<?> containerStorage, Method getInventorySize, Class<?> enderChestStorage) {
    }
}
