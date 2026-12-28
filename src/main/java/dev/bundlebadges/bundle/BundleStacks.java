package dev.bundlebadges.bundle;

import java.util.List;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.item.BundleItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ItemStackTemplate;
import net.minecraft.world.item.component.BundleContents;
import org.apache.commons.lang3.math.Fraction;

public final class BundleStacks {
    private BundleStacks() {
    }

    public static boolean isSingleBundle(ItemStack stack) {
        return !stack.isEmpty() && stack.getCount() == 1
                && stack.getItem() instanceof BundleItem
                && stack.get(DataComponents.BUNDLE_CONTENTS) != null;
    }

    public static boolean isSingleNonEmptyBundle(ItemStack stack) {
        return isSingleBundle(stack) && !stack.get(DataComponents.BUNDLE_CONTENTS).isEmpty();
    }

    /** Appends {@code count} items like {@code prototype}, split into entries of at most one full stack. */
    public static void addInStacks(List<ItemStackTemplate> entries, ItemStack prototype, int count) {
        int max = prototype.getMaxStackSize();
        for (int remaining = count; remaining > 0; remaining -= max) {
            entries.add(ItemStackTemplate.fromNonEmptyStack(prototype.copyWithCount(Math.min(remaining, max))));
        }
    }

    /**
     * The weight of one item like {@code stack} in a bundle, or null when it has no valid weight. Measured through
     * BundleContents so that vanilla's special weights for nested bundles and beehives apply.
     */
    public static Fraction unitWeight(ItemStack stack) {
        if (stack.isEmpty()) {
            return null;
        }
        return new BundleContents(List.of(ItemStackTemplate.fromNonEmptyStack(stack.copyWithCount(1)))).weight().result().orElse(null);
    }

    public static int totalCount(BundleContents contents) {
        int total = 0;
        for (ItemStackTemplate item : contents.items()) {
            total += item.count();
        }
        return total;
    }
}
