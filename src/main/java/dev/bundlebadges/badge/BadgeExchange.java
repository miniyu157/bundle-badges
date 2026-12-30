package dev.bundlebadges.badge;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ItemStackTemplate;

public final class BadgeExchange {
    public record Plan(ItemStack target, ItemStack carried, List<ItemStack> inventory) {
    }

    public record BlockPlan(ItemStackTemplate badge, ItemStack hand, List<ItemStack> inventory) {
    }

    private BadgeExchange() {
    }

    public static boolean canMergeRetrieve(ItemStackTemplate currentBadge, ItemStack stack) {
        return currentBadge != null && !stack.isEmpty()
                && stack.getCount() < stack.getMaxStackSize()
                && ItemStack.isSameItemSameComponents(currentBadge.create(), stack);
    }

    public static Optional<Plan> plan(ItemStack target, ItemStack carried,
                                      List<ItemStack> inventory, int excludedSlot) {
        if (!BadgeTarget.is(target) || target.getCount() != 1
                || !carried.isEmpty() && !BadgeData.canUseAsBadge(carried)) {
            return Optional.empty();
        }
        ItemStack result = target.copy();
        ItemStack cursor = carried.copy();
        List<ItemStack> storage = new ArrayList<>(inventory.size());
        inventory.forEach(stack -> storage.add(stack.copy()));
        ItemStackTemplate previous = result.remove(BadgeData.COMPONENT);
        if (canMergeRetrieve(previous, cursor)) {
            cursor.grow(1);
            return Optional.of(new Plan(result, cursor, List.copyOf(storage)));
        }
        if (!cursor.isEmpty()) {
            result.set(BadgeData.COMPONENT, ItemStackTemplate.fromNonEmptyStack(cursor.copyWithCount(1)));
            cursor.shrink(1);
        }
        if (previous != null) {
            ItemStack returned = previous.create();
            if (cursor.isEmpty()) {
                cursor = returned;
            } else if (ItemStack.isSameItemSameComponents(cursor, returned)
                    && cursor.getCount() < cursor.getMaxStackSize()) {
                cursor.grow(1);
            } else if (!returnToInventory(storage, returned, excludedSlot)) {
                return Optional.empty();
            }
        }
        return Optional.of(new Plan(result, cursor, List.copyOf(storage)));
    }

    public static Optional<BlockPlan> planForBlock(ItemStackTemplate currentBadge, ItemStack mainHand,
                                                   List<ItemStack> inventory, int selectedSlot) {
        return planForBlock(currentBadge, mainHand, inventory, selectedSlot, false);
    }

    public static Optional<BlockPlan> planForBlock(ItemStackTemplate currentBadge, ItemStack mainHand,
                                                   List<ItemStack> inventory, int selectedSlot,
                                                   boolean allowMergeRetrieve) {
        if ((!mainHand.isEmpty() && !BadgeData.canUseAsBadge(mainHand))
                || selectedSlot < 0 || selectedSlot >= inventory.size()) {
            return Optional.empty();
        }
        ItemStack hand = mainHand.copy();
        List<ItemStack> storage = new ArrayList<>(inventory.size());
        inventory.forEach(stack -> storage.add(stack.copy()));
        if (allowMergeRetrieve && canMergeRetrieve(currentBadge, hand)) {
            hand.grow(1);
            storage.set(selectedSlot, hand.copy());
            return Optional.of(new BlockPlan(null, hand, List.copyOf(storage)));
        }
        ItemStackTemplate nextBadge = null;
        if (!hand.isEmpty()) {
            nextBadge = ItemStackTemplate.fromNonEmptyStack(hand.copyWithCount(1));
            hand.shrink(1);
        }
        if (currentBadge != null) {
            ItemStack returned = currentBadge.create();
            if (hand.isEmpty()) {
                hand = returned;
            } else if (ItemStack.isSameItemSameComponents(hand, returned)
                    && hand.getCount() < hand.getMaxStackSize()) {
                hand.grow(1);
            } else if (!returnToInventory(storage, returned, selectedSlot)) {
                return Optional.empty();
            }
        }
        storage.set(selectedSlot, hand.copy());
        return Optional.of(new BlockPlan(nextBadge, hand, List.copyOf(storage)));
    }

    public static Optional<Plan> planRetrieve(ItemStack target, ItemStack carried,
                                              List<ItemStack> inventory, int excludedSlot) {
        if (!BadgeTarget.is(target) || target.getCount() != 1) {
            return Optional.empty();
        }
        ItemStack result = target.copy();
        ItemStack cursor = carried.copy();
        List<ItemStack> storage = new ArrayList<>(inventory.size());
        inventory.forEach(stack -> storage.add(stack.copy()));
        ItemStackTemplate previous = result.remove(BadgeData.COMPONENT);
        if (previous != null) {
            ItemStack returned = previous.create();
            if (!returnToInventory(storage, returned, excludedSlot)) {
                if (cursor.isEmpty()) {
                    cursor = returned;
                } else if (ItemStack.isSameItemSameComponents(cursor, returned)
                        && cursor.getCount() < cursor.getMaxStackSize()) {
                    cursor.grow(1);
                } else {
                    return Optional.empty();
                }
            }
        }
        return Optional.of(new Plan(result, cursor, List.copyOf(storage)));
    }

    public static Optional<BlockPlan> planBlockRetrieve(ItemStackTemplate currentBadge,
                                                        List<ItemStack> inventory, int selectedSlot) {
        if (selectedSlot < 0 || selectedSlot >= inventory.size()) {
            return Optional.empty();
        }
        List<ItemStack> storage = new ArrayList<>(inventory.size());
        inventory.forEach(stack -> storage.add(stack.copy()));
        if (currentBadge != null && !returnToInventory(storage, currentBadge.create(), -1)) {
            return Optional.empty();
        }
        return Optional.of(new BlockPlan(null, storage.get(selectedSlot).copy(), List.copyOf(storage)));
    }

    private static boolean returnToInventory(List<ItemStack> inventory, ItemStack returned, int excludedSlot) {
        for (int index = 0; index < inventory.size(); index++) {
            if (index == excludedSlot) {
                continue;
            }
            ItemStack stack = inventory.get(index);
            if (ItemStack.isSameItemSameComponents(stack, returned)
                    && stack.getCount() < stack.getMaxStackSize()) {
                stack.grow(1);
                return true;
            }
        }
        for (int index = 0; index < inventory.size(); index++) {
            if (index != excludedSlot && inventory.get(index).isEmpty()) {
                inventory.set(index, returned);
                return true;
            }
        }
        return false;
    }
}
