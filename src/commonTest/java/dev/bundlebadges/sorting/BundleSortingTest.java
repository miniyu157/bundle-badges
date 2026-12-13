package dev.bundlebadges.sorting;

import static dev.bundlebadges.test.TestSupport.check;

import dev.bundlebadges.bundle.BundleStacks;
import dev.bundlebadges.network.BundleSortRequest;
import dev.bundlebadges.network.CarriedBundleSortRequest;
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
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ItemStackTemplate;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.BundleContents;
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
        } finally {
            buffer.release();
        }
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
