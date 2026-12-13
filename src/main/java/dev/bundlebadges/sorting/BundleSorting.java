package dev.bundlebadges.sorting;

import dev.bundlebadges.bundle.BundleStacks;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.ToIntFunction;
import net.minecraft.core.Holder;
import net.minecraft.core.component.DataComponentPatch;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ItemStackTemplate;
import net.minecraft.world.item.component.BundleContents;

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
        Map<StackKey, Group> groups = new LinkedHashMap<>();
        contents.items().stream().map(template -> template.create()).filter(stack -> !stack.isEmpty()).forEach(stack -> groups.computeIfAbsent(
                        new StackKey(stack.typeHolder(), stack.getComponentsPatch()),
                        key -> new Group(stack.copyWithCount(1)))
                .count += stack.getCount());

        List<Group> ordered = new ArrayList<>(groups.values());
        ordered.sort(order(creativeOrder));

        List<ItemStackTemplate> items = new ArrayList<>();
        for (Group group : ordered) {
            BundleStacks.addInStacks(items, group.prototype, group.count);
        }
        return new BundleContents(List.copyOf(items));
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
