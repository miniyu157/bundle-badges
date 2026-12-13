package dev.bundlebadges.gathering;

import static dev.bundlebadges.test.TestSupport.check;
import static dev.bundlebadges.test.TestSupport.same;

import dev.bundlebadges.bundle.BundleStacks;
import dev.bundlebadges.gathering.BundleDumping.Destination;
import dev.bundlebadges.gathering.BundleDumping.Outcome;
import dev.bundlebadges.network.BundleDumpRequest;
import io.netty.buffer.Unpooled;
import java.util.Arrays;
import java.util.List;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.HashedStack;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.util.HashOps;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ItemStackTemplate;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.BundleContents;

public final class BundleDumpingTest {
    private BundleDumpingTest() {
    }

    public static void run() {
        mergeBeforeUsingEmptySlots();
        durability();
        competeForSpaceInBundleOrder();
        respectPlacementAndCapacity();
        distinguishNoMatchAndNoSpace();
        requestCodec();
    }

    private static void durability() {
        ItemStack fresh = new ItemStack(Items.DIAMOND_SWORD);
        ItemStack worn = fresh.copy();
        worn.set(DataComponents.DAMAGE, 42);
        var current = contents(worn);
        var result = plan(current, slot(fresh), slot(ItemStack.EMPTY));
        check(result.outcome() == Outcome.DUMPED, "A fresh sword matches a worn sword");
        same(result.destinationItems().getFirst(), fresh, "Target sword is unchanged");
        same(result.destinationItems().getLast(), worn, "Deposited sword keeps its damage");
        check(plan(current, slot(fresh)).outcome() == Outcome.NO_SPACE, "Different damage cannot merge");
        check(BundleDumping.plan(current, List.of(slot(fresh), slot(ItemStack.EMPTY)), false).outcome()
                == Outcome.NOTHING_MATCHED, "Strict deposit checks damage");
    }

    private static void mergeBeforeUsingEmptySlots() {
        ItemStack iron = new ItemStack(Items.IRON_INGOT, 63);
        ItemStack named = new ItemStack(Items.IRON_INGOT, 7);
        named.set(DataComponents.CUSTOM_NAME, Component.literal("Named"));
        BundleContents current = contents(new ItemStack(Items.IRON_INGOT, 20), named);
        //? if >=26.3 {
        var mutable = current.asMutable();
        //?} else {
        /*var mutable = new BundleContents.Mutable(current);
        *///?}
        mutable.toggleSelectedItem(1);
        current = mutable.toImmutable();
        var plan = plan(current, slot(ItemStack.EMPTY), slot(iron));
        check(plan.outcome() == Outcome.DUMPED, "Unmatched contents do not count as leftovers");
        same(plan.destinationItems().get(0), new ItemStack(Items.IRON_INGOT, 19), "Overflow uses the empty slot");
        same(plan.destinationItems().get(1), new ItemStack(Items.IRON_INGOT, 64), "Existing stack fills first");
        same(plan.contents().items().getFirst().create(), named, "Differently named item remains in the bundle");
        check(plan.contents().getSelectedItemIndex() == BundleContents.NO_SELECTED_ITEM_INDEX,
                "A successful dump clears the selection");
        check(iron.getCount() == 63 && BundleStacks.totalCount(current) == 27, "Planning leaves inputs untouched");
    }

    private static void competeForSpaceInBundleOrder() {
        var plan = plan(contents(new ItemStack(Items.IRON_INGOT, 20), new ItemStack(Items.DIRT, 2),
                        new ItemStack(Items.STONE, 4), new ItemStack(Items.STICK, 1)),
                slot(new ItemStack(Items.IRON_INGOT, 64)), slot(ItemStack.EMPTY),
                slot(new ItemStack(Items.STONE, 63)));
        check(plan.outcome() == Outcome.PARTIAL, "At least one matching item was left behind");
        same(plan.destinationItems().get(1), new ItemStack(Items.IRON_INGOT, 20),
                "A full stack establishes a match and the first bundle entry claims the empty slot");
        same(plan.destinationItems().get(2), new ItemStack(Items.STONE, 64), "The other matched stack still fills");
        List<ItemStack> remaining = plan.contents().items().stream().map(template -> template.create()).toList();
        same(remaining.get(0), new ItemStack(Items.DIRT, 2), "First unmatched entry retains its place");
        same(remaining.get(1), new ItemStack(Items.STONE, 3), "The partial entry retains its place");
        same(remaining.get(2), new ItemStack(Items.STICK, 1), "Last unmatched entry retains its place");
    }

    private static void respectPlacementAndCapacity() {
        var plan = plan(contents(new ItemStack(Items.ENDER_PEARL, 12), new ItemStack(Items.ENDER_PEARL, 8)),
                slot(new ItemStack(Items.ENDER_PEARL, 16)), new Destination(ItemStack.EMPTY, item -> 0),
                new Destination(ItemStack.EMPTY, item -> 4), slot(ItemStack.EMPTY));
        check(plan.outcome() == Outcome.DUMPED && plan.contents().isEmpty(), "All accepted items leave the bundle");
        check(plan.destinationItems().get(1).isEmpty(), "A slot that rejects placement stays empty");
        same(plan.destinationItems().get(2), new ItemStack(Items.ENDER_PEARL, 4), "Slot capacity is enforced");
        same(plan.destinationItems().get(3), new ItemStack(Items.ENDER_PEARL, 16),
                "Repeated entries can share a new stack up to the item limit");
    }

    private static void distinguishNoMatchAndNoSpace() {
        BundleContents current = contents(new ItemStack(Items.STONE, 3));
        var noMatch = plan(current, slot(ItemStack.EMPTY));
        check(noMatch.outcome() == Outcome.NOTHING_MATCHED && noMatch.contents() == current,
                "An empty container cannot establish a match");
        var noSpace = plan(current, slot(new ItemStack(Items.STONE, 64)), new Destination(ItemStack.EMPTY, item -> 0));
        check(noSpace.outcome() == Outcome.NO_SPACE && noSpace.contents() == current,
                "Matching items stay unchanged when no slot can accept them");
    }

    private static void requestCodec() {
        var registry = RegistryAccess.fromRegistryOfRegistries(BuiltInRegistries.REGISTRY);
        var hashOps = registry.createSerializationContext(HashOps.CRC32C_INSTANCE);
        ItemStack bundle = new ItemStack(Items.BUNDLE);
        bundle.set(DataComponents.BUNDLE_CONTENTS, contents(new ItemStack(Items.STONE, 3)));
        var hash = HashedStack.create(bundle, value -> value.encodeValue(hashOps).getOrThrow().asInt());
        var buffer = new RegistryFriendlyByteBuf(Unpooled.buffer(), registry);
        try {
            for (boolean carried : List.of(false, true)) {
                var request = new BundleDumpRequest(1, 2, 3, 4, carried, hash, 1L << 35, true);
                BundleDumpRequest.STREAM_CODEC.encode(buffer, request);
                check(BundleDumpRequest.STREAM_CODEC.decode(buffer).equals(request), "Dump request round trip");
            }
        } finally {
            buffer.release();
        }
    }

    private static BundleDumping.Plan plan(BundleContents current, Destination... destinations) {
        var plan = BundleDumping.plan(current, List.of(destinations), true);
        int before = Arrays.stream(destinations).map(Destination::item).mapToInt(ItemStack::getCount).sum();
        int after = plan.destinationItems().stream().mapToInt(ItemStack::getCount).sum();
        check(after - before == BundleStacks.totalCount(current) - BundleStacks.totalCount(plan.contents()),
                "Every item removed from the bundle reaches the destination");
        return plan;
    }

    private static Destination slot(ItemStack stack) {
        return new Destination(stack, ItemStack::getMaxStackSize);
    }

    private static BundleContents contents(ItemStack... items) {
        return new BundleContents(Arrays.stream(items)
                .map(ItemStackTemplate::fromNonEmptyStack).toList());
    }
}
