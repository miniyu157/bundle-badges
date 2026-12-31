package dev.bundlebadges.gathering;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.function.ToIntFunction;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ItemStackTemplate;
import net.minecraft.world.item.component.BundleContents;
import net.minecraft.world.item.component.ItemContainerContents;

public final class BundleDumping {
    public enum Outcome {
        DUMPED,
        PARTIAL,
        NOTHING_MATCHED,
        NO_SPACE
    }

    /** Capacity is the maximum total stack count the slot accepts for an item, or zero if it rejects the item. */
    public record Destination(ItemStack item, ToIntFunction<ItemStack> capacity) {
    }

    public record Plan(Outcome outcome, BundleContents contents, List<ItemStack> destinationItems) {
    }

    public record SlotsPlan(Outcome outcome, List<ItemStack> slots, List<ItemStack> destinationItems) {
    }

    public record ContainerPlan(Outcome outcome, ItemContainerContents contents, List<ItemStack> destinationItems) {
    }

    private BundleDumping() {
    }

    public static Plan plan(BundleContents current, List<Destination> destinations, boolean ignoreDurability) {
        return plan(current, destinations, ignoreDurability, false);
    }

    public static Plan plan(BundleContents current, List<Destination> destinations, boolean ignoreDurability,
                            boolean dumpAll) {
        List<ItemStack> items = current.items().stream().map(ItemStackTemplate::create).toList();
        SlotsPlan plan = planSlots(items, destinations, ignoreDurability, dumpAll);
        if (plan.outcome() == Outcome.NOTHING_MATCHED || plan.outcome() == Outcome.NO_SPACE) {
            return new Plan(plan.outcome(), current, plan.destinationItems());
        }
        List<ItemStackTemplate> contents = plan.slots().stream().filter(entry -> !entry.isEmpty())
                .map(ItemStackTemplate::fromNonEmptyStack).toList();
        BundleContents result = contents.isEmpty() ? BundleContents.EMPTY : new BundleContents(contents);
        return new Plan(plan.outcome(), result, plan.destinationItems());
    }

    /**
     * Moves matching items from {@code currentSlots} into {@code destinations}, topping up identical stacks before
     * using empty slots. Remaining and partial stacks keep their original slot positions.
     */
    public static SlotsPlan planSlots(List<ItemStack> currentSlots, List<Destination> destinations,
                                      boolean ignoreDurability) {
        return planSlots(currentSlots, destinations, ignoreDurability, false);
    }

    /**
     * Moves matching items (or all items when {@code dumpAll} is true) from {@code currentSlots} into
     * {@code destinations}, topping up identical stacks before using empty slots. Remaining and partial stacks keep
     * their original slot positions.
     */
    public static SlotsPlan planSlots(List<ItemStack> currentSlots, List<Destination> destinations,
                                      boolean ignoreDurability, boolean dumpAll) {
        List<ItemStack> updated = new ArrayList<>(destinations.stream().map(Destination::item).toList());
        List<ItemStack> remaining = currentSlots.stream().map(ItemStack::copy).toList();
        List<ItemStack> matches = new ArrayList<>();
        boolean moved = false;
        for (ItemStack entry : remaining) {
            if (entry.isEmpty()) {
                continue;
            }
            StackKey key = StackKey.of(entry).forTransfer(ignoreDurability);
            boolean matched = dumpAll;
            for (int index = 0; index < destinations.size(); index++) {
                ItemStack target = destinations.get(index).item();
                if (ItemStack.isSameItemSameComponents(entry, target)) {
                    matched = true;
                    moved |= move(entry, destinations.get(index), updated, index);
                    if (entry.isEmpty()) {
                        break;
                    }
                } else if (!matched && ItemStack.isSameItem(entry, target)
                        && key.equals(StackKey.of(target).forTransfer(ignoreDurability))) {
                    // A match with different components qualifies for an empty slot only.
                    matched = true;
                }
            }
            if (matched) {
                matches.add(entry);
            }
        }
        if (matches.isEmpty()) {
            return new SlotsPlan(Outcome.NOTHING_MATCHED, copySlots(currentSlots), List.copyOf(updated));
        }

        for (ItemStack entry : matches) {
            for (int index = 0; index < destinations.size() && !entry.isEmpty(); index++) {
                if (updated.get(index).isEmpty()
                        || destinations.get(index).item().isEmpty()
                        && ItemStack.isSameItemSameComponents(entry, updated.get(index))) {
                    moved |= move(entry, destinations.get(index), updated, index);
                }
            }
        }
        if (!moved) {
            return new SlotsPlan(Outcome.NO_SPACE, copySlots(currentSlots), List.copyOf(updated));
        }

        List<ItemStack> result = remaining.stream()
                .map(entry -> entry.isEmpty() ? ItemStack.EMPTY : entry)
                .toList();
        Outcome outcome = matches.stream().anyMatch(entry -> !entry.isEmpty()) ? Outcome.PARTIAL : Outcome.DUMPED;
        return new SlotsPlan(outcome, result, List.copyOf(updated));
    }

    /**
     * Moves matching items from {@code current} into {@code destinations}. Returns empty when {@code current} exceeds
     * {@code capacity} or holds invalid stack counts.
     */
    public static Optional<ContainerPlan> planContainer(ItemContainerContents current, int capacity,
                                                        List<Destination> destinations, boolean ignoreDurability) {
        return planContainer(current, capacity, destinations, ignoreDurability, false);
    }

    /**
     * Moves matching items (or all items when {@code dumpAll} is true) from {@code current} into {@code destinations}.
     * Returns empty when {@code current} exceeds {@code capacity} or holds invalid stack counts.
     */
    public static Optional<ContainerPlan> planContainer(ItemContainerContents current, int capacity,
                                                        List<Destination> destinations, boolean ignoreDurability,
                                                        boolean dumpAll) {
        var read = ContainerSlots.read(current, capacity);
        if (read.isEmpty()) {
            return Optional.empty();
        }
        SlotsPlan plan = planSlots(read.get(), destinations, ignoreDurability, dumpAll);
        ItemContainerContents result = plan.outcome() == Outcome.NOTHING_MATCHED || plan.outcome() == Outcome.NO_SPACE
                ? current
                : ItemContainerContents.fromItems(plan.slots());
        return Optional.of(new ContainerPlan(plan.outcome(), result, plan.destinationItems()));
    }

    private static List<ItemStack> copySlots(List<ItemStack> slots) {
        return slots.stream().map(stack -> stack.isEmpty() ? ItemStack.EMPTY : stack.copy()).toList();
    }

    private static boolean move(ItemStack entry, Destination destination, List<ItemStack> updated, int index) {
        int existing = updated.get(index).getCount();
        int capacity = Math.min(entry.getMaxStackSize(), destination.capacity().applyAsInt(entry));
        int count = Math.min(entry.getCount(), capacity - existing);
        if (count <= 0) {
            return false;
        }
        updated.set(index, entry.copyWithCount(existing + count));
        entry.shrink(count);
        return true;
    }
}
