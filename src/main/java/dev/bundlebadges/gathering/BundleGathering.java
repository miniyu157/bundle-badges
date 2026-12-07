package dev.bundlebadges.gathering;

import dev.bundlebadges.bundle.BundleStacks;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import net.minecraft.core.Holder;
import net.minecraft.core.component.DataComponentPatch;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ItemStackTemplate;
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
     * Moves items identical to an entry of the bundle out of {@code sources}, taken in the given order, until the
     * bundle reaches {@code maxWeight}. Entries keep the position where they first appear in the bundle.
     * Returns empty when the current contents have no valid weight.
     */
    public static Optional<Plan> plan(BundleContents current, Fraction maxWeight, List<ItemStack> sources) {
        Fraction used = current.weight().result().orElse(null);
        if (used == null) {
            return Optional.empty();
        }
        Map<StackKey, Group> groups = new LinkedHashMap<>();
        current.itemCopies().filter(stack -> !stack.isEmpty()).forEach(stack -> groups.computeIfAbsent(
                        StackKey.of(stack), key -> new Group(stack.copyWithCount(1)))
                .count += stack.getCount());

        Fraction free = maxWeight.subtract(used);
        List<ItemStack> remaining = new ArrayList<>(sources.size());
        boolean matched = false;
        boolean leftBehind = false;
        int moved = 0;
        for (ItemStack source : sources) {
            ItemStack rest = source.copy();
            remaining.add(rest);
            Group group = rest.isEmpty() || !BundleContents.canItemBeInBundle(rest) ? null : groups.get(StackKey.of(rest));
            Fraction unit = group == null ? null : unitWeight(rest);
            if (unit == null) {
                continue;
            }
            matched = true;
            int fit = fittingCount(free, unit, rest.getCount());
            if (fit > 0) {
                group.count += fit;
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
        for (Group group : groups.values()) {
            BundleStacks.addInStacks(entries, group.prototype, group.count);
        }
        Outcome outcome = leftBehind ? Outcome.FILLED : Outcome.GATHERED;
        return Optional.of(new Plan(outcome, new BundleContents(List.copyOf(entries)), List.copyOf(remaining)));
    }

    // Measured through BundleContents so that vanilla's special weights for nested bundles and beehives apply.
    private static Fraction unitWeight(ItemStack stack) {
        return new BundleContents(List.of(ItemStackTemplate.fromNonEmptyStack(stack, 1))).weight().result().orElse(null);
    }

    private static int fittingCount(Fraction free, Fraction unit, int available) {
        if (free.compareTo(Fraction.ZERO) <= 0) {
            return 0;
        }
        Fraction units = free.divideBy(unit);
        return Math.min(available, units.getNumerator() / units.getDenominator());
    }

    private record StackKey(Holder<Item> item, DataComponentPatch components) {
        private static StackKey of(ItemStack stack) {
            return new StackKey(stack.typeHolder(), stack.getComponentsPatch());
        }
    }

    private static final class Group {
        private final ItemStack prototype;
        private int count;

        private Group(ItemStack prototype) {
            this.prototype = prototype;
        }
    }
}
