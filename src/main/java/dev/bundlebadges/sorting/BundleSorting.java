package dev.bundlebadges.sorting;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.ToIntFunction;
import net.minecraft.core.Holder;
import net.minecraft.core.component.DataComponentPatch;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.Container;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ItemStackTemplate;
import net.minecraft.world.item.component.BundleContents;
import net.minecraft.world.item.component.ItemContainerContents;

public final class BundleSorting {
    private BundleSorting() {
    }

    private static Comparator<Group> order(ToIntFunction<Item> creativeOrder) {
        return Comparator
                .comparingInt((Group group) -> creativeOrder.applyAsInt(group.prototype.getItem()))
                .thenComparing(group -> registryId(group.prototype.getItem()))
                .thenComparingInt(group -> group.prototype.getComponentsPatch().size())
                .thenComparingInt(group -> ItemStack.hashItemAndComponents(group.prototype))
                .thenComparing(Comparator.comparingInt((Group group) -> group.count).reversed());
    }

    public static BundleContents sortedContents(BundleContents contents, ToIntFunction<Item> creativeOrder) {
        List<ItemStack> before = contents.items().stream().map(ItemStackTemplate::create).toList();
        List<ItemStackTemplate> items = sortedStacks(before, creativeOrder).stream()
                .map(ItemStackTemplate::fromNonEmptyStack)
                .toList();
        return new BundleContents(items);
    }

    public static Optional<ItemContainerContents> sortedContainerContents(ItemContainerContents contents, int maxSlots,
                                                                          ToIntFunction<Item> creativeOrder) {
        if (contents == null || maxSlots <= 0) {
            return Optional.empty();
        }
        int rawCount = 0;
        List<ItemStack> before = new ArrayList<>();
        for (ItemStackTemplate template : contents.nonEmptyItems()) {
            rawCount += template.count();
            ItemStack stack = template.create();
            if (stack.isEmpty() || stack.getCount() != template.count()) {
                return Optional.empty();
            }
            before.add(stack);
        }
        if (before.isEmpty()) {
            return Optional.empty();
        }
        List<ItemStack> sorted = sortedStacks(before, creativeOrder);
        if (sorted.size() > maxSlots || totalCount(sorted) != rawCount) {
            return Optional.empty();
        }
        return Optional.of(ItemContainerContents.fromItems(sorted));
    }

    public static boolean sortContainer(Container container, ToIntFunction<Item> creativeOrder) {
        if (container == null || container.getContainerSize() <= 0 || container.getMaxStackSize() <= 0) {
            return false;
        }
        int size = container.getContainerSize();
        List<ItemStack> before = new ArrayList<>();
        for (int index = 0; index < size; index++) {
            ItemStack stack = container.getItem(index);
            if (!stack.isEmpty()) {
                before.add(stack.copy());
            }
        }
        if (before.isEmpty()) {
            return false;
        }
        List<ItemStack> sorted = sortedStacks(before, container.getMaxStackSize(), creativeOrder);
        if (sorted.size() > size || totalCount(sorted) != totalCount(before)) {
            return false;
        }
        for (int index = 0; index < size; index++) {
            container.setItem(index, index < sorted.size() ? sorted.get(index) : ItemStack.EMPTY);
        }
        container.setChanged();
        return true;
    }

    public static List<ItemStack> sortedStacks(List<ItemStack> stacks, ToIntFunction<Item> creativeOrder) {
        return sortedStacks(stacks, Integer.MAX_VALUE, creativeOrder);
    }

    static List<ItemStack> sortedStacks(List<ItemStack> stacks, int maxSlotStackSize,
                                        ToIntFunction<Item> creativeOrder) {
        Map<StackKey, Group> groups = new LinkedHashMap<>();
        for (ItemStack stack : stacks) {
            if (!stack.isEmpty()) {
                groups.computeIfAbsent(
                                new StackKey(stack.typeHolder(), stack.getComponentsPatch()),
                                key -> new Group(stack.copyWithCount(1)))
                        .count += stack.getCount();
            }
        }

        List<Group> ordered = new ArrayList<>(groups.values());
        ordered.sort(order(creativeOrder));

        List<ItemStack> result = new ArrayList<>();
        for (Group group : ordered) {
            int max = Math.max(1, Math.min(group.prototype.getMaxStackSize(), maxSlotStackSize));
            for (int remaining = group.count; remaining > 0; remaining -= max) {
                result.add(group.prototype.copyWithCount(Math.min(remaining, max)));
            }
        }
        return List.copyOf(result);
    }

    private static int totalCount(List<ItemStack> stacks) {
        int total = 0;
        for (ItemStack stack : stacks) {
            total += stack.getCount();
        }
        return total;
    }

    private static String registryId(Item item) {
        Identifier id = BuiltInRegistries.ITEM.getKey(item);
        return id == null ? "" : id.toString();
    }

    private record StackKey(Holder<Item> item, DataComponentPatch components) {
    }

    private static final class Group {
        private final ItemStack prototype;
        private int count;

        private Group(ItemStack prototype) {
            this.prototype = prototype;
        }
    }
}
