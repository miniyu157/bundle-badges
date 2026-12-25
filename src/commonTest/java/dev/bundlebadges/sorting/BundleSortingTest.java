package dev.bundlebadges.sorting;

import static dev.bundlebadges.test.TestSupport.check;

import dev.bundlebadges.bundle.BundleStacks;
import dev.bundlebadges.network.BundleSortRequest;
import dev.bundlebadges.network.CarriedBundleSortRequest;
import dev.bundlebadges.network.StorageSortRequest;
import io.netty.buffer.Unpooled;
import java.util.List;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.HashedPatchMap;
import net.minecraft.network.HashedStack;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.util.HashOps;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ItemStackTemplate;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.BundleContents;
import net.minecraft.world.item.component.ItemContainerContents;
import org.apache.commons.lang3.math.Fraction;

public final class BundleSortingTest {
    private BundleSortingTest() {
    }

    public static void run() {
        registryOrder();
        merging();
        componentOrder();
        creativeGrouping();
        unstackableItems();
        splitting();
        weightPreservation();
        selectionReset();
        emptyContents();
        idempotence();
        eligibility();
        containerSorting();
        enderChestContainerSorting();
        requestCodec();
    }

    private static void registryOrder() {
        BundleContents input = contents(
                template(new ItemStack(Items.OAK_LOG), 1),
                template(new ItemStack(Items.DIAMOND), 1),
                template(new ItemStack(Items.IRON_INGOT), 1));
        BundleContents sorted = sortByRegistryOrder(input);
        check(ids(sorted).equals(List.of("minecraft:diamond", "minecraft:iron_ingot", "minecraft:oak_log")),
                "Items are ordered by registry id");
        checkConserved(input, sorted);
    }

    private static void merging() {
        BundleContents input = contents(
                template(new ItemStack(Items.STONE), 16),
                template(new ItemStack(Items.STONE), 5));
        BundleContents sorted = sortByRegistryOrder(input);
        check(sorted.items().size() == 1, "Identical stacks merge into one entry");
        check(sorted.items().getFirst().count() == 21, "Merged entry keeps the total count");
        checkConserved(input, sorted);
    }

    private static void componentOrder() {
        ItemStack plain = new ItemStack(Items.STONE);
        ItemStack named = new ItemStack(Items.STONE);
        named.set(DataComponents.CUSTOM_NAME, Component.literal("Named"));
        ItemStack decorated = new ItemStack(Items.STONE);
        decorated.set(DataComponents.CUSTOM_NAME, Component.literal("Named"));
        decorated.set(DataComponents.ITEM_NAME, Component.literal("Item name"));

        BundleContents sorted = sortByRegistryOrder(contents(
                template(decorated, 1), template(named, 1), template(plain, 1)));
        check(sorted.items().size() == 3, "Different components stay separate");
        check(sorted.items().get(0).components().isEmpty(), "Plain item sorts first");
        check(sorted.items().get(1).components().size() == 1, "Single-component item follows");
        check(sorted.items().get(2).components().size() == 2, "Two-component item follows");
    }

    private static void creativeGrouping() {
        ItemStack blue = new ItemStack(Items.DYE.blue());
        ItemStack brown = new ItemStack(Items.DYE.brown());
        ItemStack bone = new ItemStack(Items.BONE);
        java.util.function.ToIntFunction<net.minecraft.world.item.Item> order = item -> {
            if (item == blue.getItem()) {
                return 0;
            }
            if (item == brown.getItem()) {
                return 1;
            }
            if (item == bone.getItem()) {
                return 2;
            }
            return 3;
        };
        BundleContents sorted = BundleSorting.sortedContents(contents(
                template(bone, 1), template(brown, 1), template(blue, 1)), order);
        check(sorted.items().get(0).item().value() == blue.getItem(),
                "Creative menu order groups the first dye");
        check(sorted.items().get(1).item().value() == brown.getItem(),
                "Creative menu order keeps dyes together");
        check(sorted.items().get(2).item().value() == bone.getItem(),
                "Creative menu order places other items by index");
    }

    private static void unstackableItems() {
        BundleContents input = contents(
                template(new ItemStack(Items.DIAMOND_SWORD), 1),
                template(new ItemStack(Items.DIAMOND_SWORD), 1));
        BundleContents sorted = sortByRegistryOrder(input);
        check(sorted.items().size() == 2, "Unstackable items remain separate entries");
        check(sorted.items().get(0).count() == 1 && sorted.items().get(1).count() == 1,
                "Unstackable entries keep count one");
        checkConserved(input, sorted);
    }

    private static void splitting() {
        BundleContents input = contents(
                template(new ItemStack(Items.STONE), 64),
                template(new ItemStack(Items.STONE), 64));
        BundleContents sorted = sortByRegistryOrder(input);
        check(sorted.items().size() == 2, "Overfull totals are split at max stack size");
        check(sorted.items().get(0).count() == 64 && sorted.items().get(1).count() == 64,
                "Split entries respect max stack size");
        checkConserved(input, sorted);
    }

    private static void weightPreservation() {
        ItemStack inner = new ItemStack(Items.BUNDLE);
        inner.set(DataComponents.BUNDLE_CONTENTS, contents(template(new ItemStack(Items.STONE), 1)));
        BundleContents input = contents(
                template(new ItemStack(Items.STONE), 4),
                template(new ItemStack(Items.ENDER_PEARL), 3),
                template(inner, 1));
        BundleContents sorted = sortByRegistryOrder(input);
        Fraction before = input.weight().getOrThrow(IllegalStateException::new);
        Fraction after = sorted.weight().getOrThrow(IllegalStateException::new);
        check(before.equals(after), "Sorting preserves total weight including nested bundles");
        checkConserved(input, sorted);
    }

    private static void selectionReset() {
        BundleContents input = contents(
                template(new ItemStack(Items.STONE), 1),
                template(new ItemStack(Items.DIAMOND), 1));
        //? if >=26.3 {
        var mutable = input.asMutable();
        //?} else {
        /*var mutable = new BundleContents.Mutable(input);
        *///?}
        mutable.toggleSelectedItem(0);
        BundleContents selected = mutable.toImmutable();
        check(selected.getSelectedItemIndex() == 0, "Test contents start with a selected item");
        BundleContents sorted = sortByRegistryOrder(selected);
        check(sorted.getSelectedItemIndex() == BundleContents.NO_SELECTED_ITEM_INDEX,
                "Sorting resets the selected item index");
    }

    private static void emptyContents() {
        BundleContents sorted = sortByRegistryOrder(BundleContents.EMPTY);
        check(sorted.isEmpty(), "Empty contents stay empty");
        check(sorted.items().isEmpty(), "Empty contents have no entries");
        check(BundleStacks.totalCount(sorted) == 0, "Empty contents have no items");
    }

    private static void idempotence() {
        BundleContents input = contents(
                template(new ItemStack(Items.STONE), 7),
                template(new ItemStack(Items.DIAMOND), 2),
                template(new ItemStack(Items.STONE), 9));
        BundleContents once = sortByRegistryOrder(input);
        BundleContents twice = sortByRegistryOrder(once);
        check(once.items().equals(twice.items()), "Sorting twice produces the same contents");
    }

    private static void eligibility() {
        ItemStack empty = new ItemStack(Items.BUNDLE);
        check(!BundleStacks.isSingleNonEmptyBundle(empty), "Empty bundle is not sortable");
        ItemStack filled = new ItemStack(Items.BUNDLE);
        filled.set(DataComponents.BUNDLE_CONTENTS, contents(template(new ItemStack(Items.STONE), 1)));
        check(BundleStacks.isSingleNonEmptyBundle(filled), "Non-empty bundle is sortable");
        check(!BundleStacks.isSingleNonEmptyBundle(filled.copyWithCount(2)), "Stacked bundle is not sortable");
        check(!BundleStacks.isSingleNonEmptyBundle(new ItemStack(Items.STONE)), "Ordinary item is not sortable");
        ItemStack fake = new ItemStack(Items.STONE);
        fake.set(DataComponents.BUNDLE_CONTENTS, contents(template(new ItemStack(Items.STONE), 1)));
        check(!BundleStacks.isSingleNonEmptyBundle(fake), "Bundle contents on another item are not sortable");
    }

    private static void containerSorting() {
        ItemStack namedStone = new ItemStack(Items.STONE);
        namedStone.set(DataComponents.CUSTOM_NAME, Component.literal("Named"));
        ItemContainerContents input = ItemContainerContents.fromItems(List.of(
                ItemStack.EMPTY,
                new ItemStack(Items.OAK_LOG, 10),
                ItemStack.EMPTY,
                new ItemStack(Items.STONE, 20),
                new ItemStack(Items.DIAMOND_SWORD),
                namedStone,
                new ItemStack(Items.STONE, 50),
                new ItemStack(Items.DIAMOND_SWORD)));
        ItemContainerContents sorted = BundleSorting.sortedContainerContents(input, 27, item -> 0).orElseThrow();
        List<ItemStack> items = sorted.nonEmptyItemCopyStream().toList();
        check(items.size() == 6, "Container sorting merges identical stacks and packs non-empty slots");
        check(items.get(0).is(Items.DIAMOND_SWORD) && items.get(1).is(Items.DIAMOND_SWORD),
                "Container sorting keeps unstackable items separate");
        check(items.get(2).is(Items.OAK_LOG) && items.get(2).getCount() == 10,
                "Container sorting orders by registry id");
        check(items.get(3).is(Items.STONE) && items.get(3).getCount() == 64 && items.get(3).getComponentsPatch().isEmpty(),
                "Container sorting splits merged stacks at max stack size");
        check(items.get(4).is(Items.STONE) && items.get(4).getCount() == 6 && items.get(4).getComponentsPatch().isEmpty(),
                "Container sorting keeps remainder stack after full stack");
        check(items.get(5).is(Items.STONE) && items.get(5).getComponentsPatch().size() == 1,
                "Container sorting keeps stacks with different components separate");
        check(totalCount(input.nonEmptyItemCopyStream().toList()) == totalCount(items),
                "Container sorting conserves total item count");
        ItemContainerContents twice = BundleSorting.sortedContainerContents(sorted, 27, item -> 0).orElseThrow();
        check(twice.equals(sorted), "Container sorting is idempotent");
        check(BundleSorting.sortedContainerContents(ItemContainerContents.EMPTY, 27, item -> 0).isEmpty(),
                "Empty container contents are rejected");
        check(BundleSorting.sortedContainerContents(input, 5, item -> 0).isEmpty(),
                "Container sorting rejects results exceeding slot capacity");
        ItemContainerContents overstacked = ItemContainerContents.fromItems(List.of(new ItemStack(Items.DIAMOND_SWORD, 3)));
        check(BundleSorting.sortedContainerContents(overstacked, 2, item -> 0).isEmpty(),
                "Container sorting rejects unstackable overflow");
    }

    private static void enderChestContainerSorting() {
        SimpleContainer container = new SimpleContainer(27);
        container.setItem(2, new ItemStack(Items.OAK_LOG, 5));
        container.setItem(7, new ItemStack(Items.STONE, 20));
        container.setItem(12, new ItemStack(Items.DIAMOND_SWORD));
        container.setItem(26, new ItemStack(Items.STONE, 50));
        check(BundleSorting.sortContainer(container, item -> 0), "Non-empty container sorts successfully");
        check(container.getItem(0).is(Items.DIAMOND_SWORD), "Sorted container starts at slot 0");
        check(container.getItem(1).is(Items.OAK_LOG) && container.getItem(1).getCount() == 5,
                "Sorted container packs log stack");
        check(container.getItem(2).is(Items.STONE) && container.getItem(2).getCount() == 64,
                "Sorted container splits stone at max stack size");
        check(container.getItem(3).is(Items.STONE) && container.getItem(3).getCount() == 6,
                "Sorted container keeps stone remainder");
        for (int index = 4; index < container.getContainerSize(); index++) {
            check(container.getItem(index).isEmpty(), "Trailing slots are cleared after sorting");
        }
        int total = 0;
        for (int index = 0; index < container.getContainerSize(); index++) {
            total += container.getItem(index).getCount();
        }
        check(total == 76, "Sorting container conserves total item count");

        SimpleContainer tiny = new SimpleContainer(ItemStack.EMPTY, new ItemStack(Items.DIAMOND_SWORD, 3));
        check(!BundleSorting.sortContainer(tiny, item -> 0), "Overflowing container sort fails");
        check(tiny.getItem(0).isEmpty() && tiny.getItem(1).is(Items.DIAMOND_SWORD) && tiny.getItem(1).getCount() == 3,
                "Failed container sort leaves original container unchanged");

        SimpleContainer empty = new SimpleContainer(27);
        check(!BundleSorting.sortContainer(empty, item -> 0), "Empty container sort returns false");
    }

    private static void requestCodec() {
        var registry = RegistryAccess.fromRegistryOfRegistries(BuiltInRegistries.REGISTRY);
        var hashOps = registry.createSerializationContext(HashOps.CRC32C_INSTANCE);
        HashedPatchMap.HashGenerator hasher = value -> value.encodeValue(hashOps).getOrThrow().asInt();
        ItemStack bundle = new ItemStack(Items.BUNDLE);
        BundleContents contents = contents(template(new ItemStack(Items.STONE), 3));
        bundle.set(DataComponents.BUNDLE_CONTENTS, contents);
        var request = new BundleSortRequest(1, 2, 3, 4, HashedStack.create(bundle, hasher));
        var buffer = new RegistryFriendlyByteBuf(Unpooled.buffer(), registry);
        try {
            BundleSortRequest.STREAM_CODEC.encode(buffer, request);
            var decoded = BundleSortRequest.STREAM_CODEC.decode(buffer);
            check(decoded.equals(request), "Sort request network round trip");
            check(decoded.target().matches(bundle, hasher), "Current bundle digest accepted");
            ItemStack changed = bundle.copy();
            changed.set(DataComponents.BUNDLE_CONTENTS, contents(template(new ItemStack(Items.STONE), 2)));
            check(!decoded.target().matches(changed, hasher), "Changed bundle contents digest rejected");
            var carried = new CarriedBundleSortRequest(5, 6, 7, HashedStack.create(bundle, hasher));
            CarriedBundleSortRequest.STREAM_CODEC.encode(buffer, carried);
            check(CarriedBundleSortRequest.STREAM_CODEC.decode(buffer).equals(carried),
                    "Carried sort request network round trip");

            ItemStack shulker = new ItemStack(Items.SHULKER_BOX);
            shulker.set(DataComponents.CONTAINER, ItemContainerContents.fromItems(List.of(new ItemStack(Items.STONE, 4))));
            var storageSlot = new StorageSortRequest(8, 9, 10, 11, false, HashedStack.create(shulker, hasher));
            StorageSortRequest.STREAM_CODEC.encode(buffer, storageSlot);
            var decodedStorageSlot = StorageSortRequest.STREAM_CODEC.decode(buffer);
            check(decodedStorageSlot.equals(storageSlot), "Storage sort request network round trip");
            check(decodedStorageSlot.target().matches(shulker, hasher), "Current shulker digest accepted");
            ItemStack changedShulker = shulker.copy();
            changedShulker.set(DataComponents.CONTAINER,
                    ItemContainerContents.fromItems(List.of(new ItemStack(Items.STONE, 3))));
            check(!decodedStorageSlot.target().matches(changedShulker, hasher), "Changed shulker contents digest rejected");
            var storageCarried = new StorageSortRequest(12, 9, 10, -1, true, HashedStack.create(shulker, hasher));
            StorageSortRequest.STREAM_CODEC.encode(buffer, storageCarried);
            check(StorageSortRequest.STREAM_CODEC.decode(buffer).equals(storageCarried),
                    "Carried storage sort request network round trip");
        } finally {
            buffer.release();
        }
    }

    private static int totalCount(List<ItemStack> stacks) {
        return stacks.stream().mapToInt(ItemStack::getCount).sum();
    }

    private static BundleContents sortByRegistryOrder(BundleContents contents) {
        return BundleSorting.sortedContents(contents, item -> 0);
    }

    private static BundleContents contents(ItemStackTemplate... items) {
        return new BundleContents(List.of(items));
    }

    private static ItemStackTemplate template(ItemStack stack, int count) {
        return ItemStackTemplate.fromNonEmptyStack(stack.copyWithCount(count));
    }

    private static List<String> ids(BundleContents contents) {
        return contents.items().stream()
                .map(item -> BuiltInRegistries.ITEM.getKey(item.item().value()).toString())
                .toList();
    }

    private static void checkConserved(BundleContents before, BundleContents after) {
        check(BundleStacks.totalCount(before) == BundleStacks.totalCount(after),
                "Sorting conserves the total item count");
    }
}
