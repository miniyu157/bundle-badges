package dev.bundlebadges.gathering;

import dev.bundlebadges.bundle.BundleStacks;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ItemStackTemplate;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.BundleContents;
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

    private BundleGathering() {
    }

    /**
     * Moves items matching an entry of the bundle out of {@code sources}, taken in the given order, until the
     * bundle reaches {@code maxWeight}. Entries keep the position where they first appear in the bundle.
     * Returns empty when the current contents have no valid weight.
     */
    public static Optional<Plan> plan(BundleContents current, Fraction maxWeight, List<ItemStack> sources,
                                      boolean ignoreDurability) {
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
                matches.add(key.forTransfer(ignoreDurability));
                add(groups, mergeable, key, stack, stack.getCount());
            }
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
            if (!matches.contains(key.forTransfer(ignoreDurability))) {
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
        Outcome outcome = leftBehind ? Outcome.FILLED : Outcome.GATHERED;
        return Optional.of(new Plan(outcome, new BundleContents(List.copyOf(entries)), List.copyOf(remaining)));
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
