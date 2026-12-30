package dev.bundlebadges.gathering;

import static dev.bundlebadges.test.TestSupport.check;
import static dev.bundlebadges.test.TestSupport.same;

import dev.bundlebadges.bundle.BundleStacks;
import dev.bundlebadges.network.BundleGatherRequest;
import dev.bundlebadges.network.CarriedBundleGatherRequest;
import dev.bundlebadges.network.StorageTransferRequest;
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
import net.minecraft.world.item.component.ItemContainerContents;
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
        emptyBadgeSeed();
        containerAndSlotGathering();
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

    private static void emptyBadgeSeed() {
        // Empty bundle matches the badge seed without inserting the seed itself.
        List<ItemStack> sources = List.of(new ItemStack(Items.STONE, 10), new ItemStack(Items.DIRT, 3));
        var emptyGathered = BundleGathering.plan(BundleContents.EMPTY, Fraction.ONE, sources, true, false,
                new ItemStack(Items.STONE)).orElseThrow();
        check(emptyGathered.outcome() == BundleGathering.Outcome.GATHERED, "Empty bundle gathers matching badge seed");
        check(BundleStacks.totalCount(emptyGathered.contents()) == 10, "Badge seed is not duplicated into contents");
        check(emptyGathered.remaining().get(0).isEmpty(), "Seed-matching source is emptied");
        same(emptyGathered.remaining().get(1), new ItemStack(Items.DIRT, 3), "Unmatched item stays in source");

        var emptyNoMatch = BundleGathering.plan(BundleContents.EMPTY, Fraction.ONE, List.of(new ItemStack(Items.DIRT, 3)),
                true, false, new ItemStack(Items.STONE)).orElseThrow();
        check(emptyNoMatch.outcome() == BundleGathering.Outcome.NOTHING_MATCHED
                        && emptyNoMatch.contents() == BundleContents.EMPTY,
                "Empty bundle with unmatched seed keeps BundleContents.EMPTY");

        // Durability flag and suspicious stew effect rules apply to the seed.
        ItemStack fresh = new ItemStack(Items.DIAMOND_SWORD);
        ItemStack worn = fresh.copy();
        worn.set(DataComponents.DAMAGE, 42);
        var lenientSword = BundleGathering.plan(BundleContents.EMPTY, Fraction.ONE, List.of(worn), true, false, fresh)
                .orElseThrow();
        check(lenientSword.outcome() == BundleGathering.Outcome.GATHERED
                        && lenientSword.remaining().getFirst().isEmpty(),
                "Empty bundle seed respects ignoreDurability=true");
        same(lenientSword.contents().items().getFirst().create(), worn, "Gathered sword preserves its damage");
        var strictSword = BundleGathering.plan(BundleContents.EMPTY, Fraction.ONE, List.of(worn), false, false, fresh)
                .orElseThrow();
        check(strictSword.outcome() == BundleGathering.Outcome.NOTHING_MATCHED,
                "Empty bundle seed respects ignoreDurability=false");

        ItemStack stewA = new ItemStack(Items.SUSPICIOUS_STEW);
        stewA.set(DataComponents.SUSPICIOUS_STEW_EFFECTS, new SuspiciousStewEffects(List.of(
                new SuspiciousStewEffects.Entry(MobEffects.POISON, 100))));
        ItemStack stewB = new ItemStack(Items.SUSPICIOUS_STEW);
        stewB.set(DataComponents.SUSPICIOUS_STEW_EFFECTS, new SuspiciousStewEffects(List.of(
                new SuspiciousStewEffects.Entry(MobEffects.NIGHT_VISION, 200))));
        var stewGather = BundleGathering.plan(BundleContents.EMPTY, Fraction.ONE, List.of(stewB), false, false, stewA)
                .orElseThrow();
        check(stewGather.outcome() == BundleGathering.Outcome.GATHERED,
                "Empty bundle stew seed ignores hidden effects");
        same(stewGather.contents().items().getFirst().create(), stewB, "Gathered stew keeps its own effects");

        // Non-empty bundle ignores the decorative badge seed.
        var nonEmpty = BundleGathering.plan(contents(new ItemStack(Items.DIRT, 2)), Fraction.ONE,
                List.of(new ItemStack(Items.STONE, 4)), true, false, new ItemStack(Items.STONE)).orElseThrow();
        check(nonEmpty.outcome() == BundleGathering.Outcome.NOTHING_MATCHED,
                "Non-empty bundle ignores badge seed");

        // Empty container honors the seed, respecting mayPlace and ignoreDurability; non-empty ignores it.
        var emptyContainer = BundleGathering.planContainer(ItemContainerContents.EMPTY, 3,
                stack -> !stack.is(Items.SHULKER_BOX),
                List.of(new ItemStack(Items.STONE, 5), new ItemStack(Items.DIRT, 2)), true,
                new ItemStack(Items.STONE)).orElseThrow();
        check(emptyContainer.outcome() == BundleGathering.Outcome.GATHERED,
                "Empty container gathers matching badge seed");
        check(ContainerSlots.totalCount(emptyContainer.contents()) == 5,
                "Container badge seed is not duplicated into contents");
        same(emptyContainer.remaining().get(1), new ItemStack(Items.DIRT, 2), "Unmatched item stays in source");

        var blockedContainer = BundleGathering.planContainer(ItemContainerContents.EMPTY, 3,
                stack -> !stack.is(Items.SHULKER_BOX), List.of(new ItemStack(Items.SHULKER_BOX)), true,
                new ItemStack(Items.SHULKER_BOX)).orElseThrow();
        check(blockedContainer.outcome() == BundleGathering.Outcome.NOTHING_MATCHED
                        && blockedContainer.contents() == ItemContainerContents.EMPTY,
                "Empty container seed still respects mayPlace");

        var strictContainer = BundleGathering.planContainer(ItemContainerContents.EMPTY, 3, stack -> true,
                List.of(worn), false, fresh).orElseThrow();
        check(strictContainer.outcome() == BundleGathering.Outcome.NOTHING_MATCHED,
                "Empty container seed respects ignoreDurability=false");

        var nonEmptyContainer = BundleGathering.planContainer(
                ItemContainerContents.fromItems(List.of(new ItemStack(Items.DIRT, 2))), 3, stack -> true,
                List.of(new ItemStack(Items.STONE, 5)), true, new ItemStack(Items.STONE)).orElseThrow();
        check(nonEmptyContainer.outcome() == BundleGathering.Outcome.NOTHING_MATCHED,
                "Non-empty container ignores badge seed");
    }

    private static void containerAndSlotGathering() {
        ItemStack fresh = new ItemStack(Items.DIAMOND_SWORD);
        ItemStack worn = fresh.copy();
        worn.set(DataComponents.DAMAGE, 12);
        ItemStack stewA = new ItemStack(Items.SUSPICIOUS_STEW);
        stewA.set(DataComponents.SUSPICIOUS_STEW_EFFECTS, new SuspiciousStewEffects(List.of(
                new SuspiciousStewEffects.Entry(MobEffects.POISON, 100))));
        ItemStack stewB = new ItemStack(Items.SUSPICIOUS_STEW);
        stewB.set(DataComponents.SUSPICIOUS_STEW_EFFECTS, new SuspiciousStewEffects(List.of(
                new SuspiciousStewEffects.Entry(MobEffects.NIGHT_VISION, 200))));
        ItemContainerContents current = ItemContainerContents.fromItems(List.of(
                ItemStack.EMPTY,
                new ItemStack(Items.STONE, 60),
                ItemStack.EMPTY,
                fresh,
                stewA));
        List<ItemStack> sources = List.of(
                new ItemStack(Items.STONE, 10),
                worn,
                stewB,
                new ItemStack(Items.SHULKER_BOX),
                new ItemStack(Items.DIRT, 3));
        var plan = BundleGathering.planContainer(current, 5, stack -> !stack.is(Items.SHULKER_BOX), sources, true)
                .orElseThrow();
        check(plan.outcome() == BundleGathering.Outcome.FILLED, "Container gather reports leftovers when slots fill");
        var slots = ContainerSlots.read(plan.contents(), 5).orElseThrow();
        same(slots.get(1), new ItemStack(Items.STONE, 64), "Existing partial stack fills in place");
        same(slots.get(0), new ItemStack(Items.STONE, 6), "Overflow fills the first empty slot");
        same(slots.get(2), worn, "Worn sword fills the next empty slot with its damage intact");
        same(slots.get(3), fresh, "Existing sword keeps its slot index");
        same(slots.get(4), stewA, "Existing stew keeps its slot index and effect");
        check(ContainerSlots.totalCount(plan.contents()) - ContainerSlots.totalCount(current)
                        == ContainerSlots.totalCount(sources) - ContainerSlots.totalCount(plan.remaining()),
                "Container gathering conserves items");
        same(plan.remaining().get(2), stewB, "Stew left behind when container has no room for it");
        same(plan.remaining().get(3), new ItemStack(Items.SHULKER_BOX), "Rejected item stays in source");
        same(plan.remaining().get(4), new ItemStack(Items.DIRT, 3), "Unmatched item stays in source");
        check(sources.getFirst().getCount() == 10, "Container gathering leaves sources untouched");

        var roomierPlan = BundleGathering.planContainer(current, 6, stack -> !stack.is(Items.SHULKER_BOX),
                List.of(new ItemStack(Items.SHULKER_BOX), stewB), true).orElseThrow();
        check(roomierPlan.outcome() == BundleGathering.Outcome.GATHERED, "Stew gathers ignoring effect differences");
        same(roomierPlan.remaining().getFirst(), new ItemStack(Items.SHULKER_BOX), "mayPlace blocks shulker nesting");
        same(ContainerSlots.read(roomierPlan.contents(), 6).orElseThrow().get(0), stewB,
                "Gathered stew keeps its original effect");

        var strict = BundleGathering.planContainer(current, 6, stack -> true, List.of(worn), false).orElseThrow();
        check(strict.outcome() == BundleGathering.Outcome.NOTHING_MATCHED && strict.contents() == current,
                "Strict container gathering checks durability");
        var full = BundleGathering.planContainer(
                ItemContainerContents.fromItems(List.of(new ItemStack(Items.STONE, 64))), 1, stack -> true,
                List.of(new ItemStack(Items.STONE, 5)), true).orElseThrow();
        check(full.outcome() == BundleGathering.Outcome.BUNDLE_FULL, "Full container reports BUNDLE_FULL");

        ItemContainerContents overstacked = ItemContainerContents.fromItems(List.of(new ItemStack(Items.DIAMOND_SWORD, 3)));
        check(BundleGathering.planContainer(overstacked, 2, stack -> true,
                        List.of(new ItemStack(Items.DIAMOND_SWORD)), true).isEmpty(),
                "Container gathering rejects overstacked templates");
        check(BundleGathering.planContainer(current, 3, stack -> true, List.of(), true).isEmpty(),
                "Container gathering rejects contents exceeding capacity");

        var limited = BundleGathering.planSlots(
                List.of(new ItemStack(Items.STONE, 10), ItemStack.EMPTY, ItemStack.EMPTY), 16, stack -> true,
                List.of(new ItemStack(Items.STONE, 25)), true).orElseThrow();
        check(limited.outcome() == BundleGathering.Outcome.GATHERED, "Slot gathering fits within custom stack limit");
        check(limited.slots().get(0).getCount() == 16 && limited.slots().get(1).getCount() == 16
                        && limited.slots().get(2).getCount() == 3,
                "Slot gathering splits across empty slots respecting maxSlotStackSize");
    }

    private static void requestCodec() {
        var registry = RegistryAccess.fromRegistryOfRegistries(BuiltInRegistries.REGISTRY);
        var hashOps = registry.createSerializationContext(HashOps.CRC32C_INSTANCE);
        HashedPatchMap.HashGenerator hasher = value -> value.encodeValue(hashOps).getOrThrow().asInt();
        ItemStack bundle = new ItemStack(Items.BUNDLE);
        bundle.set(DataComponents.BUNDLE_CONTENTS, contents(new ItemStack(Items.STONE, 3)));
        var request = new BundleGatherRequest(1, 2, 3, 4, HashedStack.create(bundle, hasher), 1L << 35, true);
        var carried = new CarriedBundleGatherRequest(5, 6, 7, 8, HashedStack.create(bundle, hasher), -1L, false);
        ItemStack shulker = new ItemStack(Items.SHULKER_BOX);
        shulker.set(DataComponents.CONTAINER, ItemContainerContents.fromItems(List.of(new ItemStack(Items.STONE, 4))));
        var shulkerHash = HashedStack.create(shulker, hasher);
        var buffer = new RegistryFriendlyByteBuf(Unpooled.buffer(), registry);
        try {
            BundleGatherRequest.STREAM_CODEC.encode(buffer, request);
            CarriedBundleGatherRequest.STREAM_CODEC.encode(buffer, carried);
            check(BundleGatherRequest.STREAM_CODEC.decode(buffer).equals(request), "Gather request network round trip");
            check(CarriedBundleGatherRequest.STREAM_CODEC.decode(buffer).equals(carried),
                    "Carried gather request network round trip");
            for (boolean isCarried : List.of(false, true)) {
                for (boolean isDump : List.of(false, true)) {
                    var storageReq = new StorageTransferRequest(9, 2, 3, isCarried ? -1 : 4, isCarried, isDump,
                            shulkerHash, 1L << 35, !isDump);
                    StorageTransferRequest.STREAM_CODEC.encode(buffer, storageReq);
                    var decoded = StorageTransferRequest.STREAM_CODEC.decode(buffer);
                    check(decoded.equals(storageReq), "Storage transfer request round trip");
                    check(decoded.target().matches(shulker, hasher), "Storage transfer digest matches shulker");
                }
            }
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
