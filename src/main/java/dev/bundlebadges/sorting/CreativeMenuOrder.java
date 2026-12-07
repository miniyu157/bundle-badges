package dev.bundlebadges.sorting;

import dev.bundlebadges.BundleBadges;
import java.util.HashMap;
import java.util.Map;
import java.util.function.ToIntFunction;
import net.minecraft.core.HolderLookup;
import net.minecraft.world.flag.FeatureFlagSet;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

public final class CreativeMenuOrder {
    private static boolean warned;

    private CreativeMenuOrder() {
    }

    public static ToIntFunction<Item> current(FeatureFlagSet features, HolderLookup.Provider registries) {
        try {
            CreativeModeTabs.tryRebuildTabContents(features, false, registries);
            Map<Item, Integer> order = new HashMap<>();
            int index = 0;
            for (ItemStack stack : CreativeModeTabs.searchTab().getSearchTabDisplayItems()) {
                order.putIfAbsent(stack.getItem(), index++);
            }
            if (order.isEmpty()) {
                return item -> 0;
            }
            return item -> order.getOrDefault(item, Integer.MAX_VALUE);
        } catch (RuntimeException exception) {
            if (!warned) {
                warned = true;
                BundleBadges.LOGGER.warn("Failed to build creative menu sort order; using registry order", exception);
            }
            return item -> 0;
        }
    }
}
