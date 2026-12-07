package dev.bundlebadges.compat;

import dev.bundlebadges.BundleBadges;
import java.lang.reflect.Method;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.world.item.ItemStack;
import org.apache.commons.lang3.math.Fraction;

/**
 * Reads bundle capacity from Item Interactions, through which Metal Bundles raises it. The API is accessed reflectively
 * so that neither mod is needed to build or run Bundle Badges.
 */
public final class ItemInteractionsCompat {
    private static final String STORAGE_PACKAGE = "fuzs.iteminteractions.common.api.v2.world.item.storage.";

    private static Api api;
    private static boolean unavailable;

    private ItemInteractionsCompat() {
    }

    /**
     * The weight {@code bundle} can hold. Without Item Interactions, or when its API cannot be read, vanilla's capacity
     * is used, which can only leave a larger bundle underfilled.
     */
    public static Fraction maxBundleWeight(ItemStack bundle) {
        Api loaded = api();
        if (loaded == null) {
            return Fraction.ONE;
        }
        try {
            Object storage = loaded.storage().invoke(loaded.ofItem().invoke(null, bundle));
            if (loaded.bundleStorage().isInstance(storage)) {
                return (Fraction) loaded.maxWeight().invoke(storage, bundle);
            }
        } catch (ReflectiveOperationException | RuntimeException exception) {
            disable(exception);
        }
        return Fraction.ONE;
    }

    private static Api api() {
        if (api != null || unavailable) {
            return api;
        }
        if (!FabricLoader.getInstance().isModLoaded("iteminteractions")) {
            unavailable = true;
            return null;
        }
        try {
            Class<?> holder = Class.forName(STORAGE_PACKAGE + "ItemStorageHolder");
            Class<?> bundleStorage = Class.forName(STORAGE_PACKAGE + "BundleContentsStorage");
            api = new Api(holder.getMethod("ofItem", ItemStack.class), holder.getMethod("storage"),
                    bundleStorage, bundleStorage.getMethod("getMaxWeight", ItemStack.class));
        } catch (ReflectiveOperationException | RuntimeException exception) {
            disable(exception);
        }
        return api;
    }

    private static void disable(Exception exception) {
        api = null;
        unavailable = true;
        BundleBadges.LOGGER.warn("Cannot read bundle capacity from Item Interactions; using vanilla capacity", exception);
    }

    private record Api(Method ofItem, Method storage, Class<?> bundleStorage, Method maxWeight) {
    }
}
