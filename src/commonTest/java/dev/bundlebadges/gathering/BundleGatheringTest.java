package dev.bundlebadges.gathering;

import static dev.bundlebadges.test.TestSupport.check;
import static dev.bundlebadges.test.TestSupport.same;

import dev.bundlebadges.bundle.BundleStacks;
import dev.bundlebadges.network.BundleGatherRequest;
import dev.bundlebadges.network.CarriedBundleGatherRequest;
import io.netty.buffer.Unpooled;
import java.util.Arrays;
import java.util.List;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.HashedPatchMap;
import net.minecraft.network.HashedStack;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.util.HashOps;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ItemStackTemplate;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.BundleContents;
import net.minecraft.world.item.component.SuspiciousStewEffects;
import org.apache.commons.lang3.math.Fraction;

public final class BundleGatheringTest {
    private BundleGatheringTest() {
    }

    public static void run() {
        exactMatchesOnly();
        durability();
        suspiciousStew();
        partialCapacity();
        fullBundle();
        takingOrder();
        bundleOrder();
        largerCapacityAndSplitting();
        nestedAndUnstackableWeights();
        noMatches();
        inventoryScope();
        lockMask();
        requestCodec();
    }

    private static void suspiciousStew() {
        ItemStack first = new ItemStack(Items.SUSPICIOUS_STEW);
        first.set(DataComponents.SUSPICIOUS_STEW_EFFECTS, new SuspiciousStewEffects(List.of(
                new SuspiciousStewEffects.Entry(MobEffects.POISON, 100))));
        ItemStack second = new ItemStack(Items.SUSPICIOUS_STEW);
        second.set(DataComponents.SUSPICIOUS_STEW_EFFECTS, new SuspiciousStewEffects(List.of(
                new SuspiciousStewEffects.Entry(MobEffects.NIGHT_VISION, 200))));
        ItemStack named = second.copy();
        named.set(DataComponents.CUSTOM_NAME, Component.literal("Named"));
        for (boolean ignoreDurability : List.of(true, false)) {
            var gathered = BundleGathering.plan(contents(first), Fraction.getFraction(3, 1),
                    List.of(named, second, first), ignoreDurability).orElseThrow();
            check(gathered.outcome() == BundleGathering.Outcome.GATHERED, "Stew effects never filter gathering");
            same(gathered.remaining().getFirst(), named, "Stew names still matter");
            var bowls = gathered.contents().items();
            same(bowls.get(0).create(), first, "Original stew stays first");
            same(bowls.get(1).create(), second, "Different effect and duration survive gathering");
            same(bowls.get(2).create(), first, "Matching effects do not reorder bowls");

            var target = new BundleDumping.Destination(first, ItemStack::getMaxStackSize);
            var empty = new BundleDumping.Destination(ItemStack.EMPTY, ItemStack::getMaxStackSize);
            var dumped = BundleDumping.plan(contents(named, second), List.of(target, empty), ignoreDurability);
            check(dumped.outcome() == BundleDumping.Outcome.DUMPED, "Stew effects never filter deposit");
            same(dumped.contents().items().getFirst().create(), named, "Named stew stays in the bundle");
            same(dumped.destinationItems().getFirst(), first, "Destination stew keeps its effect");
            same(dumped.destinationItems().getLast(), second, "Deposited stew keeps its effect");
        }
    }

    private static void durability() {
        ItemStack fresh = new ItemStack(Items.DIAMOND_SWORD);
        ItemStack worn = fresh.copy();
        worn.set(DataComponents.DAMAGE, 42);
        ItemStack named = worn.copy();
        named.set(DataComponents.CUSTOM_NAME, Component.literal("Named"));
        var current = contents(fresh);
        var capacity = Fraction.getFraction(2, 1);
        var result = plan(current, capacity, List.of(named, worn));
        same(result.remaining().getFirst(), named, "Different names still prevent gathering");
        check(result.remaining().getLast().isEmpty(), "Worn sword is gathered");
        same(result.contents().items().getFirst().create(), fresh, "Original sword is unchanged");
        same(result.contents().items().getLast().create(), worn, "Gathered sword keeps its damage");
        check(plan(current, Fraction.ONE, List.of(worn)).outcome() == BundleGathering.Outcome.BUNDLE_FULL,
                "Ignoring durability does not bypass capacity");
        check(BundleGathering.plan(current, capacity, List.of(worn), false).orElseThrow().outcome()
                == BundleGathering.Outcome.NOTHING_MATCHED, "Strict gathering checks damage");
    }

    private static void exactMatchesOnly() {
        ItemStack named = new ItemStack(Items.STONE, 5);
        named.set(DataComponents.CUSTOM_NAME, Component.literal("Named"));
        List<ItemStack> sources = List.of(new ItemStack(Items.STONE, 10), named, new ItemStack(Items.DIRT, 3));
        var plan = plan(contents(new ItemStack(Items.STONE, 4)), Fraction.ONE, sources);
        check(plan.outcome() == BundleGathering.Outcome.GATHERED, "Matching stone is gathered");
        check(plan.contents().items().size() == 1 && plan.contents().items().getFirst().count() == 14,
                "Gathered stone merges into the existing entry");
        check(plan.remaining().get(0).isEmpty(), "Matching source is emptied");
        same(plan.remaining().get(1), named, "Items with different data stay in place");
        same(plan.remaining().get(2), new ItemStack(Items.DIRT, 3), "Items absent from the bundle stay in place");
        check(sources.get(0).getCount() == 10, "Sources are not mutated");
    }

    private static void partialCapacity() {
        var plan = plan(contents(new ItemStack(Items.STONE, 60)), Fraction.ONE, List.of(new ItemStack(Items.STONE, 10)));
        check(plan.outcome() == BundleGathering.Outcome.FILLED, "Gathering reports items left behind by a full bundle");
        check(plan.remaining().getFirst().getCount() == 6, "Items beyond capacity stay in the source");
        check(BundleStacks.totalCount(plan.contents()) == 64, "Bundle is filled to capacity");
    }

    private static void fullBundle() {
        BundleContents current = contents(new ItemStack(Items.STONE, 64));
        var plan = plan(current, Fraction.ONE, List.of(new ItemStack(Items.STONE, 5)));
        check(plan.outcome() == BundleGathering.Outcome.BUNDLE_FULL, "Full bundle reports that it is full");
        check(plan.contents().equals(current), "Full bundle keeps its contents");
        check(plan.remaining().getFirst().getCount() == 5, "Full bundle takes nothing");
    }

    private static void takingOrder() {
        var plan = plan(contents(new ItemStack(Items.STONE, 60)), Fraction.ONE,
                List.of(new ItemStack(Items.STONE, 3), new ItemStack(Items.STONE, 5)));
        check(plan.remaining().get(0).isEmpty() && plan.remaining().get(1).getCount() == 4,
                "Sources are taken in the given order");
    }

    private static void bundleOrder() {
        BundleContents current = new BundleContents(List.of(template(new ItemStack(Items.STONE, 2)),
                template(new ItemStack(Items.DIAMOND, 1)), template(new ItemStack(Items.STONE, 3))));
        //? if >=26.3 {
        var mutable = current.asMutable();
        //?} else {
        /*var mutable = new BundleContents.Mutable(current);
        *///?}
        mutable.toggleSelectedItem(1);
        current = mutable.toImmutable();
        var plan = plan(current, Fraction.ONE, List.of(new ItemStack(Items.DIAMOND, 2), new ItemStack(Items.STONE, 1)));
        var items = plan.contents().items();
        check(items.size() == 2, "Entries of the same item are merged");
        check(items.get(0).item().value() == Items.STONE && items.get(0).count() == 6,
                "Stone stays at its first position");
        check(items.get(1).item().value() == Items.DIAMOND && items.get(1).count() == 3,
                "Diamond keeps its position after stone");
        check(plan.contents().getSelectedItemIndex() == BundleContents.NO_SELECTED_ITEM_INDEX,
                "Gathering clears the selected item");
    }

    private static void largerCapacityAndSplitting() {
        var plan = plan(contents(new ItemStack(Items.ENDER_PEARL, 15)), Fraction.getFraction(2, 1),
                List.of(new ItemStack(Items.ENDER_PEARL, 3)));
        var items = plan.contents().items();
        check(items.size() == 2 && items.get(0).count() == 16 && items.get(1).count() == 2,
                "Totals beyond one stack are split at the max stack size");
        check(plan.remaining().getFirst().isEmpty(), "Larger capacity accepts items beyond vanilla capacity");
        check(plan.outcome() == BundleGathering.Outcome.GATHERED, "Gathering every match reports no leftovers");
    }

    private static void nestedAndUnstackableWeights() {
        var nested = plan(contents(new ItemStack(Items.BUNDLE)), Fraction.ONE,
                List.of(new ItemStack(Items.BUNDLE), new ItemStack(Items.BUNDLE), new ItemStack(Items.BUNDLE)));
        check(nested.remaining().stream().allMatch(ItemStack::isEmpty), "Empty nested bundles use their vanilla weight");
        check(nested.contents().items().size() == 4, "Unstackable bundles stay separate entries");
        var swords = plan(contents(new ItemStack(Items.DIAMOND_SWORD)), Fraction.getFraction(2, 1),
                List.of(new ItemStack(Items.DIAMOND_SWORD), new ItemStack(Items.DIAMOND_SWORD)));
        check(swords.remaining().get(0).isEmpty() && swords.remaining().get(1).getCount() == 1,
                "An unstackable item fills a whole unit of capacity");
        check(swords.outcome() == BundleGathering.Outcome.FILLED, "A match left behind is reported");
    }

    private static void noMatches() {
        var unmatched = plan(contents(new ItemStack(Items.STONE)), Fraction.ONE, List.of(new ItemStack(Items.DIRT, 3)));
        check(unmatched.outcome() == BundleGathering.Outcome.NOTHING_MATCHED, "No matching item is reported");
        check(unmatched.remaining().getFirst().getCount() == 3, "Unmatched sources stay in place");
        var empty = plan(BundleContents.EMPTY, Fraction.ONE, List.of(new ItemStack(Items.STONE, 3)));
        check(empty.outcome() == BundleGathering.Outcome.NOTHING_MATCHED, "An empty bundle matches nothing");
        var none = plan(contents(new ItemStack(Items.STONE)), Fraction.ONE, List.of());
        check(none.outcome() == BundleGathering.Outcome.NOTHING_MATCHED, "No sources match nothing");
    }

    private static void inventoryScope() {
        check(GatherScope.firstInventorySource(0).orElse(-1) == 0
                        && GatherScope.firstInventorySource(8).orElse(-1) == 0,
                "An anchor in the hotbar draws from the hotbar and main inventory");
        check(GatherScope.firstInventorySource(9).orElse(-1) == 9
                        && GatherScope.firstInventorySource(35).orElse(-1) == 9,
                "An anchor in the main inventory leaves the hotbar alone");
        check(GatherScope.firstInventorySource(36).isEmpty() && GatherScope.firstInventorySource(40).isEmpty(),
                "Equipment and offhand slots are unsupported");
    }

    private static void lockMask() {
        long mask = GatherScope.lockMask(List.of(0, 9, 35, 63, -1, 64));
        check(GatherScope.isLocked(mask, 0) && GatherScope.isLocked(mask, 9) && GatherScope.isLocked(mask, 35)
                        && GatherScope.isLocked(mask, 63),
                "Locked inventory indices are marked");
        check(!GatherScope.isLocked(mask, 1) && !GatherScope.isLocked(mask, 34), "Unlocked indices are not marked");
        check(mask == (1L | 1L << 9 | 1L << 35 | 1L << 63), "Indices outside the mask are ignored");
        check(!GatherScope.isLocked(-1L, -1) && !GatherScope.isLocked(-1L, 64), "Indices outside the mask are unlocked");
    }

    private static void requestCodec() {
        var registry = RegistryAccess.fromRegistryOfRegistries(BuiltInRegistries.REGISTRY);
        var hashOps = registry.createSerializationContext(HashOps.CRC32C_INSTANCE);
        HashedPatchMap.HashGenerator hasher = value -> value.encodeValue(hashOps).getOrThrow().asInt();
        ItemStack bundle = new ItemStack(Items.BUNDLE);
        bundle.set(DataComponents.BUNDLE_CONTENTS, contents(new ItemStack(Items.STONE, 3)));
        var request = new BundleGatherRequest(1, 2, 3, 4, HashedStack.create(bundle, hasher), 1L << 35, true);
        var carried = new CarriedBundleGatherRequest(5, 6, 7, 8, HashedStack.create(bundle, hasher), -1L, false);
        var buffer = new RegistryFriendlyByteBuf(Unpooled.buffer(), registry);
        try {
            BundleGatherRequest.STREAM_CODEC.encode(buffer, request);
            CarriedBundleGatherRequest.STREAM_CODEC.encode(buffer, carried);
            check(BundleGatherRequest.STREAM_CODEC.decode(buffer).equals(request), "Gather request network round trip");
            check(CarriedBundleGatherRequest.STREAM_CODEC.decode(buffer).equals(carried),
                    "Carried gather request network round trip");
        } finally {
            buffer.release();
        }
    }

    /** Plans a gather and checks that every item leaving a source arrives in the bundle. */
    private static BundleGathering.Plan plan(BundleContents current, Fraction maxWeight, List<ItemStack> sources) {
        var plan = BundleGathering.plan(current, maxWeight, sources, true)
                .orElseThrow(() -> new AssertionError("Expected a gathering plan"));
        int taken = sources.stream().mapToInt(ItemStack::getCount).sum()
                - plan.remaining().stream().mapToInt(ItemStack::getCount).sum();
        check(taken == BundleStacks.totalCount(plan.contents()) - BundleStacks.totalCount(current),
                "Gathering conserves items");
        check(plan.contents().weight().getOrThrow(IllegalStateException::new).compareTo(maxWeight) <= 0
                        || plan.contents().equals(current),
                "Gathering never exceeds capacity");
        return plan;
    }

    private static BundleContents contents(ItemStack... stacks) {
        return new BundleContents(Arrays.stream(stacks).map(BundleGatheringTest::template).toList());
    }

    private static ItemStackTemplate template(ItemStack stack) {
        return ItemStackTemplate.fromNonEmptyStack(stack);
    }
}
