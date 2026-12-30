package dev.bundlebadges.gathering;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.function.Predicate;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ItemStackTemplate;
import net.minecraft.world.item.component.BundleContents;
import net.minecraft.world.item.component.ItemContainerContents;
import org.apache.commons.lang3.math.Fraction;

/**
 * Pure planners for transferring matching items between two portable containers (bundle, shulker box, or ender chest)
 * without mutating inputs.
 */
public final class PortableTransfer {
    public enum Outcome {
        TRANSFERRED,
        PARTIAL,
        NOTHING_MATCHED,
        NO_SPACE
    }

    public record ToBundlePlan(Outcome outcome, List<ItemStack> sourceSlots, BundleContents receiver) {
    }

    public record ToSlotsPlan(Outcome outcome, List<ItemStack> sourceSlots, List<ItemStack> receiverSlots) {
    }

    private PortableTransfer() {
    }

    public static Optional<List<ItemStack>> readBundle(BundleContents contents) {
        if (contents == null) {
            return Optional.empty();
        }
        List<ItemStack> items = new ArrayList<>();
        for (ItemStackTemplate template : contents.items()) {
            ItemStack stack = template.create();
            if (stack.isEmpty() || stack.getCount() != template.count()) {
                return Optional.empty();
            }
            items.add(stack);
        }
        return Optional.of(List.copyOf(items));
    }

    public static Optional<BundleContents> toBundleContents(List<ItemStack> slots) {
        List<ItemStackTemplate> items = slots.stream()
                .filter(stack -> !stack.isEmpty())
                .map(ItemStackTemplate::fromNonEmptyStack)
                .toList();
        BundleContents result = items.isEmpty() ? BundleContents.EMPTY : new BundleContents(items);
        return result.weight().error().isPresent() ? Optional.empty() : Optional.of(result);
    }

    public static Optional<List<ItemStack>> readContainer(ItemContainerContents contents, int capacity) {
        return ContainerSlots.read(contents, capacity);
    }

    public static ItemContainerContents toContainerContents(List<ItemStack> slots) {
        return ItemContainerContents.fromItems(slots);
    }

    public static Optional<ToBundlePlan> planIntoBundle(List<ItemStack> sourceSlots, BundleContents receiver,
                                                        Fraction maxWeight, boolean ignoreDurability,
                                                        boolean partialFirst) {
        return planIntoBundle(sourceSlots, receiver, maxWeight, ignoreDurability, partialFirst, false);
    }

    public static Optional<ToBundlePlan> planIntoBundle(List<ItemStack> sourceSlots, BundleContents receiver,
                                                        Fraction maxWeight, boolean ignoreDurability,
                                                        boolean partialFirst, boolean matchAll) {
        return planIntoBundle(sourceSlots, receiver, maxWeight, ignoreDurability, partialFirst, matchAll,
                ItemStack.EMPTY);
    }

    public static Optional<ToBundlePlan> planIntoBundle(List<ItemStack> sourceSlots, BundleContents receiver,
                                                        Fraction maxWeight, boolean ignoreDurability,
                                                        boolean partialFirst, boolean matchAll,
                                                        ItemStack emptyMatchSeed) {
        if (sourceSlots == null || receiver == null || maxWeight == null) {
            return Optional.empty();
        }
        int[] order = partialFirst ? gatherOrder(sourceSlots) : forwardOrder(sourceSlots.size());
        List<ItemStack> orderedSources = orderedStacks(sourceSlots, order);
        var planned = BundleGathering.plan(receiver, maxWeight, orderedSources, ignoreDurability, matchAll,
                emptyMatchSeed);
        if (planned.isEmpty()) {
            return Optional.empty();
        }
        BundleGathering.Plan plan = planned.get();
        List<ItemStack> remainingSlots = applyOrder(sourceSlots, order, plan.remaining());
        return Optional.of(new ToBundlePlan(mapOutcome(plan.outcome()), remainingSlots, plan.contents()));
    }

    public static Optional<ToSlotsPlan> planIntoSlots(List<ItemStack> sourceSlots, List<ItemStack> receiverSlots,
                                                      int receiverMaxStackSize, Predicate<ItemStack> receiverMayPlace,
                                                      boolean ignoreDurability, boolean partialFirst) {
        return planIntoSlots(sourceSlots, receiverSlots, receiverMaxStackSize, receiverMayPlace, ignoreDurability,
                partialFirst, false, ItemStack.EMPTY);
    }

    public static Optional<ToSlotsPlan> planIntoSlots(List<ItemStack> sourceSlots, List<ItemStack> receiverSlots,
                                                      int receiverMaxStackSize, Predicate<ItemStack> receiverMayPlace,
                                                      boolean ignoreDurability, boolean partialFirst, boolean matchAll) {
        return planIntoSlots(sourceSlots, receiverSlots, receiverMaxStackSize, receiverMayPlace, ignoreDurability,
                partialFirst, matchAll, ItemStack.EMPTY);
    }

    public static Optional<ToSlotsPlan> planIntoSlots(List<ItemStack> sourceSlots, List<ItemStack> receiverSlots,
                                                      int receiverMaxStackSize, Predicate<ItemStack> receiverMayPlace,
                                                      boolean ignoreDurability, boolean partialFirst, boolean matchAll,
                                                      ItemStack emptyMatchSeed) {
        if (sourceSlots == null || receiverSlots == null || receiverSlots.isEmpty() || receiverMaxStackSize <= 0) {
            return Optional.empty();
        }
        int[] order = partialFirst ? gatherOrder(sourceSlots) : forwardOrder(sourceSlots.size());
        List<ItemStack> orderedSources = orderedStacks(sourceSlots, order);
        var planned = BundleGathering.planSlots(receiverSlots, receiverMaxStackSize, receiverMayPlace, orderedSources,
                ignoreDurability, matchAll, emptyMatchSeed);
        if (planned.isEmpty()) {
            return Optional.empty();
        }
        BundleGathering.SlotsPlan plan = planned.get();
        List<ItemStack> remainingSlots = applyOrder(sourceSlots, order, plan.remaining());
        return Optional.of(new ToSlotsPlan(mapOutcome(plan.outcome()), remainingSlots, plan.slots()));
    }

    private static Outcome mapOutcome(BundleGathering.Outcome outcome) {
        return switch (outcome) {
            case GATHERED -> Outcome.TRANSFERRED;
            case FILLED -> Outcome.PARTIAL;
            case NOTHING_MATCHED -> Outcome.NOTHING_MATCHED;
            case BUNDLE_FULL -> Outcome.NO_SPACE;
        };
    }

    private static int[] gatherOrder(List<ItemStack> slots) {
        List<Integer> partial = new ArrayList<>();
        List<Integer> full = new ArrayList<>();
        for (int index = slots.size() - 1; index >= 0; index--) {
            ItemStack stack = slots.get(index);
            if (!stack.isEmpty()) {
                (stack.getCount() < stack.getMaxStackSize() ? partial : full).add(index);
            }
        }
        int[] order = new int[partial.size() + full.size()];
        int pos = 0;
        for (int index : partial) {
            order[pos++] = index;
        }
        for (int index : full) {
            order[pos++] = index;
        }
        return order;
    }

    private static int[] forwardOrder(int size) {
        int[] order = new int[size];
        for (int index = 0; index < size; index++) {
            order[index] = index;
        }
        return order;
    }

    private static List<ItemStack> orderedStacks(List<ItemStack> slots, int[] order) {
        List<ItemStack> ordered = new ArrayList<>(order.length);
        for (int index : order) {
            ordered.add(slots.get(index));
        }
        return ordered;
    }

    private static List<ItemStack> applyOrder(List<ItemStack> original, int[] order, List<ItemStack> remaining) {
        List<ItemStack> updated = new ArrayList<>(original.stream()
                .map(stack -> stack.isEmpty() ? ItemStack.EMPTY : stack.copy())
                .toList());
        for (int index = 0; index < order.length; index++) {
            ItemStack rest = remaining.get(index);
            updated.set(order[index], rest.isEmpty() ? ItemStack.EMPTY : rest);
        }
        return List.copyOf(updated);
    }
}
