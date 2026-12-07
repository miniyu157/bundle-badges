package dev.bundlebadges.bundle;

import java.util.List;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.item.BundleItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ItemStackTemplate;
import net.minecraft.world.item.component.BundleContents;

public final class BundleStacks {
    private BundleStacks() {
    }

    public static boolean isSingleNonEmptyBundle(ItemStack stack) {
        if (stack.isEmpty() || stack.getCount() != 1 || !(stack.getItem() instanceof BundleItem)) {
            return false;
        }
        BundleContents contents = stack.get(DataComponents.BUNDLE_CONTENTS);
        return contents != null && !contents.isEmpty();
    }

    /** Appends {@code count} items like {@code prototype}, split into entries of at most one full stack. */
    public static void addInStacks(List<ItemStackTemplate> entries, ItemStack prototype, int count) {
        int max = prototype.getMaxStackSize();
        for (int remaining = count; remaining > 0; remaining -= max) {
            entries.add(ItemStackTemplate.fromNonEmptyStack(prototype, Math.min(remaining, max)));
        }
    }

    public static int totalCount(BundleContents contents) {
        int total = 0;
        for (ItemStackTemplate item : contents.items()) {
            total += item.count();
        }
        return total;
    }
}
