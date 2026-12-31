package dev.bundlebadges.gathering;

import static dev.bundlebadges.test.TestSupport.check;
import static dev.bundlebadges.test.TestSupport.same;

import dev.bundlebadges.bundle.BundleStacks;
import dev.bundlebadges.gathering.BundleDumping.Destination;
import dev.bundlebadges.gathering.BundleDumping.Outcome;
import dev.bundlebadges.network.BundleDumpRequest;
import dev.bundlebadges.network.ContainerDepositRequest;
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
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ItemStackTemplate;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.BundleContents;
import net.minecraft.world.item.component.ItemContainerContents;
import net.minecraft.world.item.component.SuspiciousStewEffects;

public final class BundleDumpingTest {
    private BundleDumpingTest() {
    }

    public static void run() {
        mergeBeforeUsingEmptySlots();
        durability();
        competeForSpaceInBundleOrder();
        respectPlacementAndCapacity();
        distinguishNoMatchAndNoSpace();
        containerAndSlotDumping();
        dumpAll();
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

    private static void containerAndSlotDumping() {
        ItemStack iron = new ItemStack(Items.IRON_INGOT, 63);
        ItemStack fresh = new ItemStack(Items.DIAMOND_SWORD);
        ItemStack worn = fresh.copy();
        worn.set(DataComponents.DAMAGE, 33);
        ItemStack stewA = new ItemStack(Items.SUSPICIOUS_STEW);
        stewA.set(DataComponents.SUSPICIOUS_STEW_EFFECTS, new SuspiciousStewEffects(List.of(
                new SuspiciousStewEffects.Entry(MobEffects.POISON, 100))));
        ItemStack stewB = new ItemStack(Items.SUSPICIOUS_STEW);
        stewB.set(DataComponents.SUSPICIOUS_STEW_EFFECTS, new SuspiciousStewEffects(List.of(
                new SuspiciousStewEffects.Entry(MobEffects.NIGHT_VISION, 200))));
        ItemContainerContents current = ItemContainerContents.fromItems(List.of(
                ItemStack.EMPTY,
                new ItemStack(Items.IRON_INGOT, 20),
                new ItemStack(Items.DIRT, 5),
                worn,
                stewB));
        var destinations = List.of(slot(iron), slot(fresh), slot(stewA), slot(ItemStack.EMPTY));
        var partial = BundleDumping.planContainer(current, 9, destinations, true).orElseThrow();
        check(partial.outcome() == Outcome.PARTIAL, "Container dump reports PARTIAL when empty slot runs out");
        var remainingSlots = ContainerSlots.read(partial.contents(), 9).orElseThrow();
        same(partial.destinationItems().get(0), new ItemStack(Items.IRON_INGOT, 64),
                "Container dump tops up existing stack first");
        same(partial.destinationItems().get(3), new ItemStack(Items.IRON_INGOT, 19),
                "Overflow uses the empty destination slot");
        check(remainingSlots.get(1).isEmpty(), "Fully dumped slot becomes empty");
        same(remainingSlots.get(2), new ItemStack(Items.DIRT, 5), "Unmatched slot keeps its position");
        same(remainingSlots.get(3), worn, "Unplaced matching sword keeps its slot");
        same(remainingSlots.get(4), stewB, "Unplaced matching stew keeps its slot");
        check(ContainerSlots.totalCount(current) - ContainerSlots.totalCount(partial.contents())
                        == ContainerSlots.totalCount(partial.destinationItems())
                        - ContainerSlots.totalCount(destinations.stream().map(Destination::item).toList()),
                "Container dump conserves items");

        var strict = BundleDumping.planContainer(
                ItemContainerContents.fromItems(List.of(worn)), 9, List.of(slot(fresh), slot(ItemStack.EMPTY)), false)
                .orElseThrow();
        check(strict.outcome() == Outcome.NOTHING_MATCHED, "Strict container dump checks durability");

        var noSpace = BundleDumping.planContainer(
                ItemContainerContents.fromItems(List.of(new ItemStack(Items.STONE, 2))), 9,
                List.of(slot(new ItemStack(Items.STONE, 64))), true).orElseThrow();
        check(noSpace.outcome() == Outcome.NO_SPACE, "Container dump reports NO_SPACE when destinations are full");

        var emptied = BundleDumping.planContainer(
                ItemContainerContents.fromItems(List.of(ItemStack.EMPTY, stewB)), 9,
                List.of(slot(stewA), slot(ItemStack.EMPTY)), true).orElseThrow();
        check(emptied.outcome() == Outcome.DUMPED && emptied.contents() == ItemContainerContents.EMPTY,
                "Fully emptied container returns ItemContainerContents.EMPTY");
        same(emptied.destinationItems().getLast(), stewB, "Deposited stew keeps its effect");

        ItemContainerContents overstacked = ItemContainerContents.fromItems(List.of(new ItemStack(Items.DIAMOND_SWORD, 3)));
        check(BundleDumping.planContainer(overstacked, 2, List.of(slot(ItemStack.EMPTY)), true).isEmpty(),
                "Container dump rejects overstacked templates");
        check(BundleDumping.planContainer(current, 3, destinations, true).isEmpty(),
                "Container dump rejects contents exceeding capacity");
    }

    private static void dumpAll() {
        // Bundle dumpAll into empty slots respects slot rejection and merges repeated entries.
        BundleContents bundle = contents(new ItemStack(Items.STONE, 20), new ItemStack(Items.DIRT, 5),
                new ItemStack(Items.STONE, 10));
        //? if >=26.3 {
        var mutable = bundle.asMutable();
        //?} else {
        /*var mutable = new BundleContents.Mutable(bundle);
        *///?}
        mutable.toggleSelectedItem(0);
        bundle = mutable.toImmutable();
        var intoEmpty = BundleDumping.plan(bundle,
                List.of(new Destination(ItemStack.EMPTY, item -> 0), slot(ItemStack.EMPTY), slot(ItemStack.EMPTY)),
                true, true);
        check(intoEmpty.outcome() == Outcome.DUMPED && intoEmpty.contents().isEmpty(),
                "Bundle dumpAll empties into empty slots");
        check(intoEmpty.contents().getSelectedItemIndex() == BundleContents.NO_SELECTED_ITEM_INDEX,
                "Bundle dumpAll clears selected item");
        check(intoEmpty.destinationItems().get(0).isEmpty(), "Bundle dumpAll respects rejecting slot");
        same(intoEmpty.destinationItems().get(1), new ItemStack(Items.STONE, 30),
                "Bundle dumpAll merges repeated entries in new slot");
        same(intoEmpty.destinationItems().get(2), new ItemStack(Items.DIRT, 5),
                "Bundle dumpAll places remaining items in next empty slot");

        // Bundle dumpAll into non-empty slots tops up existing identical stacks first, reports PARTIAL when full.
        var partial = BundleDumping.plan(contents(new ItemStack(Items.STONE, 10), new ItemStack(Items.DIRT, 4)),
                List.of(slot(new ItemStack(Items.STONE, 60)), slot(ItemStack.EMPTY)), true, true);
        check(partial.outcome() == Outcome.PARTIAL, "Bundle dumpAll reports PARTIAL when space runs out");
        same(partial.destinationItems().get(0), new ItemStack(Items.STONE, 64),
                "Bundle dumpAll tops up matching stack first");
        same(partial.destinationItems().get(1), new ItemStack(Items.STONE, 6),
                "Bundle dumpAll overflows into empty slot");
        check(BundleStacks.totalCount(partial.contents()) == 4
                        && partial.contents().items().getFirst().item().value() == Items.DIRT,
                "Bundle dumpAll leaves unplaced item in bundle");

        // Bundle dumpAll reports NO_SPACE when all destinations are full or reject placement.
        var noSpace = BundleDumping.plan(bundle,
                List.of(slot(new ItemStack(Items.COBBLESTONE, 64)), new Destination(ItemStack.EMPTY, item -> 0)),
                true, true);
        check(noSpace.outcome() == Outcome.NO_SPACE && noSpace.contents() == bundle,
                "Bundle dumpAll reports NO_SPACE without mutating bundle");

        // Container dumpAll empties to EMPTY, reports PARTIAL preserving slots, and reports NO_SPACE preserving current.
        ItemContainerContents shulker = ItemContainerContents.fromItems(List.of(
                ItemStack.EMPTY,
                new ItemStack(Items.IRON_INGOT, 5),
                new ItemStack(Items.DIRT, 3)));
        var emptied = BundleDumping.planContainer(shulker, 9,
                List.of(slot(ItemStack.EMPTY), slot(ItemStack.EMPTY)), true, true).orElseThrow();
        check(emptied.outcome() == Outcome.DUMPED && emptied.contents() == ItemContainerContents.EMPTY,
                "Container dumpAll empties to ItemContainerContents.EMPTY");
        same(emptied.destinationItems().get(0), new ItemStack(Items.IRON_INGOT, 5),
                "Container dumpAll places first item");
        same(emptied.destinationItems().get(1), new ItemStack(Items.DIRT, 3),
                "Container dumpAll places second item");

        var containerPartial = BundleDumping.planContainer(shulker, 9, List.of(slot(ItemStack.EMPTY)), true, true)
                .orElseThrow();
        check(containerPartial.outcome() == Outcome.PARTIAL, "Container dumpAll reports PARTIAL");
        var leftSlots = ContainerSlots.read(containerPartial.contents(), 9).orElseThrow();
        check(leftSlots.get(1).isEmpty(), "Dumped container slot becomes empty");
        same(leftSlots.get(2), new ItemStack(Items.DIRT, 3), "Unplaced container slot keeps its index");

        var containerNoSpace = BundleDumping.planContainer(shulker, 9,
                List.of(slot(new ItemStack(Items.COBBLESTONE, 64))), true, true).orElseThrow();
        check(containerNoSpace.outcome() == Outcome.NO_SPACE && containerNoSpace.contents() == shulker,
                "Container dumpAll reports NO_SPACE preserving current contents");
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
                for (boolean dumpAll : List.of(false, true)) {
                    var deposit = new ContainerDepositRequest(5, 6, 7, 8, carried, hash, 1L << 35, true, dumpAll);
                    ContainerDepositRequest.STREAM_CODEC.encode(buffer, deposit);
                    check(ContainerDepositRequest.STREAM_CODEC.decode(buffer).equals(deposit),
                            "Container deposit request round trip");
                }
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
