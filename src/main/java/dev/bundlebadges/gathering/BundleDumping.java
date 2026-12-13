package dev.bundlebadges.gathering;

import java.util.ArrayList;
import java.util.List;
import java.util.function.ToIntFunction;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ItemStackTemplate;
import net.minecraft.world.item.component.BundleContents;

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

    private BundleDumping() {
    }

    public static Plan plan(BundleContents current, List<Destination> destinations, boolean ignoreDurability) {
        List<ItemStack> updated = new ArrayList<>(destinations.stream().map(Destination::item).toList());
        List<ItemStack> remaining = current.items().stream().map(template -> template.create()).toList();
        List<ItemStack> matches = new ArrayList<>();
        boolean moved = false;
        for (ItemStack entry : remaining) {
            StackKey key = ignoreDurability ? StackKey.of(entry).withoutDamage() : null;
            boolean matched = false;
            for (int index = 0; index < destinations.size(); index++) {
                ItemStack target = destinations.get(index).item();
                if (ItemStack.isSameItemSameComponents(entry, target)) {
                    matched = true;
                    moved |= move(entry, destinations.get(index), updated, index);
                    if (entry.isEmpty()) {
                        break;
                    }
                } else if (!matched && ignoreDurability && ItemStack.isSameItem(entry, target)
                        && key.equals(StackKey.of(target).withoutDamage())) {
                    // A different durability qualifies the entry for an empty slot only.
                    matched = true;
                }
            }
            if (matched) {
                matches.add(entry);
            }
        }
        if (matches.isEmpty()) {
            return new Plan(Outcome.NOTHING_MATCHED, current, List.copyOf(updated));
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
            return new Plan(Outcome.NO_SPACE, current, List.copyOf(updated));
        }

        List<ItemStackTemplate> contents = remaining.stream().filter(entry -> !entry.isEmpty())
                .map(ItemStackTemplate::fromNonEmptyStack).toList();
        BundleContents result = contents.isEmpty() ? BundleContents.EMPTY : new BundleContents(contents);
        Outcome outcome = matches.stream().anyMatch(entry -> !entry.isEmpty()) ? Outcome.PARTIAL : Outcome.DUMPED;
        return new Plan(outcome, result, List.copyOf(updated));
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
