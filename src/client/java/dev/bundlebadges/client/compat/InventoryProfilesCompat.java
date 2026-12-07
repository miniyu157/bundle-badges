package dev.bundlebadges.client.compat;

import dev.bundlebadges.BundleBadges;
import dev.bundlebadges.gathering.GatherScope;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;
import java.util.OptionalLong;
import net.fabricmc.loader.api.FabricLoader;

/**
 * Reads the player inventory slots locked in Inventory Profiles Next. Locks exist only on the client, so they are sent
 * along with gather requests. The API is accessed reflectively so that the mod is not needed to build or run Bundle
 * Badges.
 */
public final class InventoryProfilesCompat {
    private static Api api;
    private static boolean absent;
    private static boolean failed;

    private InventoryProfilesCompat() {
    }

    /**
     * The locked player inventory slots as a {@link GatherScope#lockMask}. Nothing is locked while locking is disabled
     * in the mod or its temporary unlock key is held. Empty when the mod is loaded but cannot be read, since gathering
     * would then risk taking from slots the player wants left alone.
     */
    public static OptionalLong lockedSlots() {
        Api loaded = api();
        if (loaded == null) {
            return failed ? OptionalLong.empty() : OptionalLong.of(0);
        }
        try {
            List<Integer> indices = new ArrayList<>();
            for (Object index : (Iterable<?>) loaded.lockedSlots().invoke(loaded.instance().invoke(null))) {
                if (index instanceof Integer value) {
                    indices.add(value);
                }
            }
            return OptionalLong.of(GatherScope.lockMask(indices));
        } catch (ReflectiveOperationException | RuntimeException exception) {
            disable(exception);
            return OptionalLong.empty();
        }
    }

    private static Api api() {
        if (api != null || absent || failed) {
            return api;
        }
        if (!FabricLoader.getInstance().isModLoaded("inventoryprofilesnext")) {
            absent = true;
            return null;
        }
        try {
            Class<?> ipn = Class.forName("org.anti_ad.mc.ipn.api.access.IPN");
            api = new Api(ipn.getMethod("getInstance"), ipn.getMethod("getLockedSlots"));
        } catch (ReflectiveOperationException | RuntimeException exception) {
            disable(exception);
        }
        return api;
    }

    private static void disable(Exception exception) {
        api = null;
        failed = true;
        BundleBadges.LOGGER.warn("Cannot read locked slots from Inventory Profiles Next; "
                + "gathering from the player inventory is disabled", exception);
    }

    private record Api(Method instance, Method lockedSlots) {
    }
}
