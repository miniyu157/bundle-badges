package dev.bundlebadges.gathering;

import dev.bundlebadges.bundle.BundleStacks;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.Predicate;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ItemStackTemplate;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.BundleContents;
import net.minecraft.world.item.component.ItemContainerContents;
import org.apache.commons.lang3.math.Fraction;

public final class BundleGathering {
    public enum Outcome {
        GATHERED,
        /** Some matching items were gathered, but the bundle filled up before taking them all. */
        FILLED,
        NOTHING_MATCHED,
        BUNDLE_FULL
    }

    /** The new bundle contents, and what remains of each source stack in the order they were given. */
    public record Plan(Outcome outcome, BundleContents contents, List<ItemStack> remaining) {
    }

    /** The updated storage slots, and what remains of each source stack in the order they were given. */
    public record SlotsPlan(Outcome outcome, List<ItemStack> slots, List<ItemStack> remaining) {
    }

    /** The new container contents, and what remains of each source stack in the order they were given. */
    public record ContainerPlan(Outcome outcome, ItemContainerContents contents, List<ItemStack> remaining) {
    }

    private BundleGathering() {
    }

    /**
     * Moves items matching an entry of {@code currentSlots} out of {@code sources}, taken in the given order,
     * topping up identical stacks before filling empty slots up to {@code maxSlotStackSize}. Existing items keep
     * their slot positions.
     */
    public static Optional<SlotsPlan> planSlots(List<ItemStack> currentSlots, int maxSlotStackSize,
                                                Predicate<ItemStack> mayPlace, List<ItemStack> sources,
                                                boolean ignoreDurability) {
        return planSlots(currentSlots, maxSlotStackSize, mayPlace, sources, ignoreDurability, false);
    }

    /**
     * Moves items out of {@code sources} into {@code currentSlots}, matching existing entries unless {@code matchAll}
     * is true. Tops up identical stacks before filling empty slots up to {@code maxSlotStackSize}.
     */
    public static Optional<SlotsPlan> planSlots(List<ItemStack> currentSlots, int maxSlotStackSize,
                                                Predicate<ItemStack> mayPlace, List<ItemStack> sources,
                                                boolean ignoreDurability, boolean matchAll) {
        return planSlots(currentSlots, maxSlotStackSize, mayPlace, sources, ignoreDurability, matchAll,
                ItemStack.EMPTY);
    }

    /**
     * Moves items out of {@code sources} into {@code currentSlots}, matching existing entries (or
     * {@code emptyMatchSeed} when all slots are empty) unless {@code matchAll} is true. Tops up identical stacks
     * before filling empty slots up to {@code maxSlotStackSize}.
     */
    public static Optional<SlotsPlan> planSlots(List<ItemStack> currentSlots, int maxSlotStackSize,
                                                Predicate<ItemStack> mayPlace, List<ItemStack> sources,
                                                boolean ignoreDurability, boolean matchAll,
                                                ItemStack emptyMatchSeed) {
        if (currentSlots == null || currentSlots.isEmpty() || maxSlotStackSize <= 0) {
            return Optional.empty();
        }
        List<ItemStack> slots = new ArrayList<>(currentSlots.stream().map(ItemStack::copy).toList());
        Set<StackKey> matches = new HashSet<>();
        if (!matchAll) {
            for (ItemStack stack : slots) {
                if (!stack.isEmpty()) {
                    matches.add(StackKey.of(stack).forTransfer(ignoreDurability));
                }
            }
            if (matches.isEmpty() && emptyMatchSeed != null && !emptyMatchSeed.isEmpty()) {
                matches.add(StackKey.of(emptyMatchSeed).forTransfer(ignoreDurability));
            }
        }
        List<ItemStack> remaining = new ArrayList<>(sources.size());
        boolean matched = false;
        boolean leftBehind = false;
        int moved = 0;
        for (ItemStack source : sources) {
            ItemStack rest = source.copy();
            remaining.add(rest);
            if (rest.isEmpty() || !mayPlace.test(rest)) {
                continue;
            }
            if (!matchAll && !matches.contains(StackKey.of(rest).forTransfer(ignoreDurability))) {
                continue;
            }
            matched = true;
            int limit = Math.min(rest.getMaxStackSize(), maxSlotStackSize);
            for (int index = 0; index < slots.size() && !rest.isEmpty(); index++) {
                ItemStack existing = slots.get(index);
                if (!existing.isEmpty() && ItemStack.isSameItemSameComponents(existing, rest)) {
                    int space = limit - existing.getCount();
                    int fit = Math.min(rest.getCount(), space);
                    if (fit > 0) {
                        existing.grow(fit);
                        rest.shrink(fit);
                        moved += fit;
                    }
                }
            }
            for (int index = 0; index < slots.size() && !rest.isEmpty(); index++) {
                if (slots.get(index).isEmpty()) {
                    int fit = Math.min(rest.getCount(), limit);
                    if (fit > 0) {
                        slots.set(index, rest.copyWithCount(fit));
                        rest.shrink(fit);
                        moved += fit;
                    }
                }
            }
            leftBehind |= !rest.isEmpty();
        }
        if (moved == 0) {
            Outcome outcome = matched ? Outcome.BUNDLE_FULL : Outcome.NOTHING_MATCHED;
            return Optional.of(new SlotsPlan(outcome, List.copyOf(slots), List.copyOf(remaining)));
        }
        Outcome outcome = leftBehind ? Outcome.FILLED : Outcome.GATHERED;
        return Optional.of(new SlotsPlan(outcome, List.copyOf(slots), List.copyOf(remaining)));
    }

    /**
     * Moves items matching an entry of {@code current} into a container of {@code capacity} slots, respecting
     * {@code mayPlace}. Returns empty when {@code current} exceeds {@code capacity} or holds invalid stack counts.
     */
    public static Optional<ContainerPlan> planContainer(ItemContainerContents current, int capacity,
                                                        Predicate<ItemStack> mayPlace, List<ItemStack> sources,
                                                        boolean ignoreDurability) {
        return planContainer(current, capacity, mayPlace, sources, ignoreDurability, ItemStack.EMPTY);
    }

    /**
     * Moves items matching an entry of {@code current} (or {@code emptyMatchSeed} when {@code current} is empty)
     * into a container of {@code capacity} slots, respecting {@code mayPlace}. Returns empty when {@code current}
     * exceeds {@code capacity} or holds invalid stack counts.
     */
    public static Optional<ContainerPlan> planContainer(ItemContainerContents current, int capacity,
                                                        Predicate<ItemStack> mayPlace, List<ItemStack> sources,
                                                        boolean ignoreDurability, ItemStack emptyMatchSeed) {
        var read = ContainerSlots.read(current, capacity);
        if (read.isEmpty()) {
            return Optional.empty();
        }
        var planned = planSlots(read.get(), Integer.MAX_VALUE, mayPlace, sources, ignoreDurability, false,
                emptyMatchSeed);
        if (planned.isEmpty()) {
            return Optional.empty();
        }
        SlotsPlan plan = planned.get();
        ItemContainerContents result = plan.outcome() == Outcome.NOTHING_MATCHED || plan.outcome() == Outcome.BUNDLE_FULL
                ? current
                : ItemContainerContents.fromItems(plan.slots());
        return Optional.of(new ContainerPlan(plan.outcome(), result, plan.remaining()));
    }

    /**
     * Moves items matching an entry of the bundle out of {@code sources}, taken in the given order, until the
     * bundle reaches {@code maxWeight}. Entries keep the position where they first appear in the bundle.
     * Returns empty when the current contents have no valid weight.
     */
    public static Optional<Plan> plan(BundleContents current, Fraction maxWeight, List<ItemStack> sources,
                                      boolean ignoreDurability) {
        return plan(current, maxWeight, sources, ignoreDurability, false);
    }

    /**
     * Moves items out of {@code sources} into the bundle, matching existing entries unless {@code matchAll} is true,
     * until the bundle reaches {@code maxWeight}. Returns empty when current or resulting contents have no valid weight.
     */
    public static Optional<Plan> plan(BundleContents current, Fraction maxWeight, List<ItemStack> sources,
                                      boolean ignoreDurability, boolean matchAll) {
        return plan(current, maxWeight, sources, ignoreDurability, matchAll, ItemStack.EMPTY);
    }

    /**
     * Moves items out of {@code sources} into the bundle, matching existing entries (or {@code emptyMatchSeed} when
     * the bundle is empty) unless {@code matchAll} is true, until the bundle reaches {@code maxWeight}. Returns empty
     * when current or resulting contents have no valid weight.
     */
    public static Optional<Plan> plan(BundleContents current, Fraction maxWeight, List<ItemStack> sources,
                                      boolean ignoreDurability, boolean matchAll, ItemStack emptyMatchSeed) {
        Fraction used = current.weight().result().orElse(null);
        if (used == null) {
            return Optional.empty();
        }
        List<Group> groups = new ArrayList<>();
        Map<StackKey, Group> mergeable = new HashMap<>();
        Set<StackKey> matches = new HashSet<>();
        for (ItemStackTemplate template : current.items()) {
            ItemStack stack = template.create();
            if (!stack.isEmpty()) {
                StackKey key = StackKey.of(stack);
                if (!matchAll) {
                    matches.add(key.forTransfer(ignoreDurability));
                }
                add(groups, mergeable, key, stack, stack.getCount());
            }
        }
        if (!matchAll && matches.isEmpty() && emptyMatchSeed != null && !emptyMatchSeed.isEmpty()) {
            matches.add(StackKey.of(emptyMatchSeed).forTransfer(ignoreDurability));
        }
        Fraction free = maxWeight.subtract(used);
        List<ItemStack> remaining = new ArrayList<>(sources.size());
        boolean matched = false;
        boolean leftBehind = false;
        int moved = 0;
        for (ItemStack source : sources) {
            ItemStack rest = source.copy();
            remaining.add(rest);
            if (rest.isEmpty() || !BundleContents.canItemBeInBundle(rest)) {
                continue;
            }
            StackKey key = StackKey.of(rest);
            if (!matchAll && !matches.contains(key.forTransfer(ignoreDurability))) {
                continue;
            }
            Fraction unit = BundleStacks.unitWeight(rest);
            if (unit == null) {
                continue;
            }
            matched = true;
            int fit = fittingCount(free, unit, rest.getCount());
            if (fit > 0) {
                add(groups, mergeable, key, rest, fit);
                free = free.subtract(unit.multiplyBy(Fraction.getFraction(fit, 1)));
                rest.shrink(fit);
                moved += fit;
            }
            leftBehind |= !rest.isEmpty();
        }
        if (moved == 0) {
            Outcome outcome = matched ? Outcome.BUNDLE_FULL : Outcome.NOTHING_MATCHED;
            return Optional.of(new Plan(outcome, current, List.copyOf(remaining)));
        }
        List<ItemStackTemplate> entries = new ArrayList<>();
        for (Group group : groups) {
            BundleStacks.addInStacks(entries, group.prototype, group.count);
        }
        BundleContents result = new BundleContents(List.copyOf(entries));
        if (result.weight().error().isPresent()) {
            return Optional.empty();
        }
        Outcome outcome = leftBehind ? Outcome.FILLED : Outcome.GATHERED;
        return Optional.of(new Plan(outcome, result, List.copyOf(remaining)));
    }

    private static void add(List<Group> groups, Map<StackKey, Group> mergeable, StackKey key, ItemStack stack, int count) {
        // Grouping bowls by their hidden effects would reveal matches through changes in order.
        Group group = mergeable.get(key);
        if (group == null) {
            group = new Group(stack.copyWithCount(1));
            groups.add(group);
            if (key.item().value() != Items.SUSPICIOUS_STEW) {
                mergeable.put(key, group);
            }
        }
        group.count += count;
    }

    private static int fittingCount(Fraction free, Fraction unit, int available) {
        if (free.compareTo(Fraction.ZERO) <= 0) {
            return 0;
        }
        Fraction units = free.divideBy(unit);
        return Math.min(available, units.getNumerator() / units.getDenominator());
    }

    private static final class Group {
        private final ItemStack prototype;
        private int count;

        private Group(ItemStack prototype) {
            this.prototype = prototype;
        }
    }
}
