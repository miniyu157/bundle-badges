package dev.bundlebadges.gathering;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import net.minecraft.core.NonNullList;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ItemStackTemplate;
import net.minecraft.world.item.component.ItemContainerContents;

final class ContainerSlots {
    private ContainerSlots() {
    }

    /**
     * Reads {@code contents} into a mutable list of exactly {@code capacity} slots. Returns empty when the contents
     * exceed {@code capacity} or any template cannot be materialized with its exact raw count.
     */
    static Optional<List<ItemStack>> read(ItemContainerContents contents, int capacity) {
        //? if >=26.3 {
        if (contents == null || capacity <= 0 || contents.size() > capacity) {
        //?} else {
        /*if (contents == null || capacity <= 0 || contents.allItemsCopyStream().count() > capacity) {
        *///?}
            return Optional.empty();
        }
        int rawCount = 0;
        for (ItemStackTemplate template : contents.nonEmptyItems()) {
            rawCount += template.count();
            ItemStack stack = template.create();
            if (stack.isEmpty() || stack.getCount() != template.count()) {
                return Optional.empty();
            }
        }
        NonNullList<ItemStack> copied = NonNullList.withSize(capacity, ItemStack.EMPTY);
        contents.copyInto(copied);
        if (totalCount(copied) != rawCount) {
            return Optional.empty();
        }
        return Optional.of(new ArrayList<>(copied));
    }

    static int totalCount(List<ItemStack> stacks) {
        int total = 0;
        for (ItemStack stack : stacks) {
            total += stack.getCount();
        }
        return total;
    }

    static int totalCount(ItemContainerContents contents) {
        int total = 0;
        for (ItemStackTemplate template : contents.nonEmptyItems()) {
            total += template.count();
        }
        return total;
    }
}
