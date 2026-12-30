package dev.bundlebadges.gathering;

import static dev.bundlebadges.test.TestSupport.check;
import static dev.bundlebadges.test.TestSupport.same;

import dev.bundlebadges.bundle.BundleStacks;
import dev.bundlebadges.gathering.PortableTransfer.Outcome;
import dev.bundlebadges.network.PortableDepositRequest;
import dev.bundlebadges.network.PortableTransferRequest;
import io.netty.buffer.Unpooled;
import java.util.Arrays;
import java.util.List;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.HashedPatchMap;
import net.minecraft.network.HashedStack;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.util.HashOps;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ItemStackTemplate;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.BundleContents;
import net.minecraft.world.item.component.ItemContainerContents;
import net.minecraft.world.item.component.SuspiciousStewEffects;
import org.apache.commons.lang3.math.Fraction;

public final class PortableTransferTest {
    private PortableTransferTest() {
    }

    public static void run() {
        bundleToBundle();
        bundleAndSlots();
        slotsToSlots();
        dumpAll();
        emptyReceiverWithBadgeSeed();
        invalidSourceRejected();
        requestCodec();
    }

    private static void bundleToBundle() {
        ItemStack fresh = new ItemStack(Items.DIAMOND_SWORD);
        ItemStack worn = fresh.copy();
        worn.set(DataComponents.DAMAGE, 25);
        ItemStack stewA = stew(MobEffects.POISON, 100);
        ItemStack stewB = stew(MobEffects.NIGHT_VISION, 200);

        BundleContents receiver = bundle(new ItemStack(Items.STONE, 60), fresh, stewA);
        List<ItemStack> sourceSlots = PortableTransfer.readBundle(
                bundle(new ItemStack(Items.STONE, 10), worn, stewB, new ItemStack(Items.DIRT, 4))).orElseThrow();

        var gathered = PortableTransfer.planIntoBundle(sourceSlots, receiver, Fraction.getFraction(6, 1), true, true)
                .orElseThrow();
        check(gathered.outcome() == Outcome.TRANSFERRED, "Larger bundle takes all matching items");
        check(gathered.sourceSlots().get(0).isEmpty() && gathered.sourceSlots().get(1).isEmpty()
                        && gathered.sourceSlots().get(2).isEmpty(),
                "Matched entries leave source bundle");
        same(gathered.sourceSlots().get(3), new ItemStack(Items.DIRT, 4), "Unmatched item stays in source bundle");
        check(BundleStacks.totalCount(gathered.receiver()) - BundleStacks.totalCount(receiver)
                        == ContainerSlots.totalCount(sourceSlots) - ContainerSlots.totalCount(gathered.sourceSlots()),
                "Bundle-to-bundle transfer conserves items");
        check(PortableTransfer.toBundleContents(gathered.sourceSlots()).orElseThrow().items().size() == 1,
                "Updated source bundle retains only unmatched entry");

        var partial = PortableTransfer.planIntoBundle(
                List.of(new ItemStack(Items.STONE, 10)),
                bundle(new ItemStack(Items.STONE, 60)),
                Fraction.ONE, true, true).orElseThrow();
        check(partial.outcome() == Outcome.PARTIAL, "Weight limit produces PARTIAL");
        same(partial.sourceSlots().getFirst(), new ItemStack(Items.STONE, 6), "Leftover stays in source bundle");
        check(BundleStacks.totalCount(partial.receiver()) == 64, "Receiver stops at max weight");

        var full = PortableTransfer.planIntoBundle(
                List.of(new ItemStack(Items.STONE, 5)),
                bundle(new ItemStack(Items.STONE, 64)),
                Fraction.ONE, true, true).orElseThrow();
        check(full.outcome() == Outcome.NO_SPACE, "Full bundle reports NO_SPACE");

        var emptied = PortableTransfer.planIntoBundle(
                List.of(new ItemStack(Items.STONE, 4)),
                bundle(new ItemStack(Items.STONE, 1)),
                Fraction.ONE, false, false).orElseThrow();
        check(emptied.outcome() == Outcome.TRANSFERRED, "Matching stack transfers completely");
        check(PortableTransfer.toBundleContents(emptied.sourceSlots()).orElseThrow() == BundleContents.EMPTY,
                "Emptied source bundle becomes BundleContents.EMPTY");

        var strict = PortableTransfer.planIntoBundle(
                List.of(worn), bundle(fresh), Fraction.getFraction(2, 1), false, true).orElseThrow();
        check(strict.outcome() == Outcome.NOTHING_MATCHED, "Strict bundle transfer checks durability");
    }

    private static void bundleAndSlots() {
        // Sparse shulker -> bundle (partialFirst = true drains partial stacks from end to start).
        ItemContainerContents shulker = ItemContainerContents.fromItems(List.of(
                new ItemStack(Items.STONE, 64),
                ItemStack.EMPTY,
                new ItemStack(Items.STONE, 3),
                new ItemStack(Items.DIRT, 5),
                new ItemStack(Items.SHULKER_BOX)));
        List<ItemStack> shulkerSlots = PortableTransfer.readContainer(shulker, 9).orElseThrow();
        BundleContents receiver = bundle(new ItemStack(Items.STONE, 60));
        var intoBundle = PortableTransfer.planIntoBundle(shulkerSlots, receiver, Fraction.ONE, true, true)
                .orElseThrow();
        check(intoBundle.outcome() == Outcome.PARTIAL, "Shulker to bundle reports PARTIAL when bundle fills");
        check(intoBundle.sourceSlots().get(2).isEmpty(), "Partial stack at slot 2 drains before full stack at slot 0");
        same(intoBundle.sourceSlots().get(0), new ItemStack(Items.STONE, 63),
                "Full stack supplies only remaining capacity");
        same(intoBundle.sourceSlots().get(3), new ItemStack(Items.DIRT, 5), "Unmatched slot keeps its position");
        same(intoBundle.sourceSlots().get(4), new ItemStack(Items.SHULKER_BOX),
                "Un-bundleable shulker box stays in source shulker");
        check(ContainerSlots.totalCount(shulkerSlots) - ContainerSlots.totalCount(intoBundle.sourceSlots())
                        == BundleStacks.totalCount(intoBundle.receiver()) - BundleStacks.totalCount(receiver),
                "Shulker-to-bundle transfer conserves items");

        var blockedShulker = PortableTransfer.planIntoBundle(
                List.of(new ItemStack(Items.SHULKER_BOX)),
                bundle(new ItemStack(Items.SHULKER_BOX)),
                Fraction.getFraction(4, 1), true, true).orElseThrow();
        check(blockedShulker.outcome() == Outcome.NOTHING_MATCHED,
                "canItemBeInBundle blocks shulker box from entering bundle even with ample weight");

        // Bundle -> sparse shulker (respects mayPlace and preserves existing slot indices).
        List<ItemStack> bundleSource = PortableTransfer.readBundle(
                bundle(new ItemStack(Items.STONE, 10), new ItemStack(Items.SHULKER_BOX))).orElseThrow();
        var intoShulker = PortableTransfer.planIntoSlots(
                bundleSource, shulkerSlots, Integer.MAX_VALUE, stack -> !stack.is(Items.SHULKER_BOX), true, false)
                .orElseThrow();
        check(intoShulker.outcome() == Outcome.TRANSFERRED, "Bundle deposits into shulker box");
        same(intoShulker.receiverSlots().get(0), new ItemStack(Items.STONE, 64), "Full slot remains full");
        same(intoShulker.receiverSlots().get(2), new ItemStack(Items.STONE, 13), "Partial slot tops up in place");
        same(intoShulker.receiverSlots().get(3), new ItemStack(Items.DIRT, 5), "Unmatched slot keeps its position");
        same(intoShulker.sourceSlots().get(1), new ItemStack(Items.SHULKER_BOX),
                "mayPlace blocks shulker box entering shulker box");
        check(ContainerSlots.totalCount(bundleSource) - ContainerSlots.totalCount(intoShulker.sourceSlots())
                        == ContainerSlots.totalCount(intoShulker.receiverSlots()) - ContainerSlots.totalCount(shulkerSlots),
                "Bundle-to-shulker transfer conserves items");
    }

    private static void slotsToSlots() {
        List<ItemStack> source = List.of(
                ItemStack.EMPTY,
                new ItemStack(Items.IRON_INGOT, 20),
                new ItemStack(Items.SHULKER_BOX),
                new ItemStack(Items.DIRT, 2));
        List<ItemStack> receiver = List.of(
                ItemStack.EMPTY,
                new ItemStack(Items.IRON_INGOT, 10),
                new ItemStack(Items.SHULKER_BOX),
                ItemStack.EMPTY);
        var plan = PortableTransfer.planIntoSlots(
                source, receiver, 16, stack -> !stack.is(Items.SHULKER_BOX), true, false).orElseThrow();
        check(plan.outcome() == Outcome.TRANSFERRED, "Slots-to-slots transfers matching allowed items");
        same(plan.receiverSlots().get(1), new ItemStack(Items.IRON_INGOT, 16), "Existing stack fills up to slot limit");
        same(plan.receiverSlots().get(0), new ItemStack(Items.IRON_INGOT, 14), "Overflow uses first empty slot");
        check(plan.sourceSlots().get(1).isEmpty(), "Source slot empties when fully transferred");
        same(plan.sourceSlots().get(2), new ItemStack(Items.SHULKER_BOX), "Rejected item stays in source");
        same(plan.sourceSlots().get(3), new ItemStack(Items.DIRT, 2), "Unmatched item stays in source");
        check(ContainerSlots.totalCount(source) + ContainerSlots.totalCount(receiver)
                        == ContainerSlots.totalCount(plan.sourceSlots())
                        + ContainerSlots.totalCount(plan.receiverSlots()),
                "Slots-to-slots transfer conserves items");

        var noMatch = PortableTransfer.planIntoSlots(
                List.of(new ItemStack(Items.COBBLESTONE, 4)), receiver, 64, stack -> true, true, true).orElseThrow();
        check(noMatch.outcome() == Outcome.NOTHING_MATCHED, "Unmatched slots report NOTHING_MATCHED");

        var noSpace = PortableTransfer.planIntoSlots(
                List.of(new ItemStack(Items.IRON_INGOT, 4)),
                List.of(new ItemStack(Items.IRON_INGOT, 64)), 64, stack -> true, true, true).orElseThrow();
        check(noSpace.outcome() == Outcome.NO_SPACE, "Full receiver slots report NO_SPACE");
    }

    private static void dumpAll() {
        // Dump all into empty and non-empty bundles.
        List<ItemStack> mixedSource = List.of(
                new ItemStack(Items.STONE, 20),
                new ItemStack(Items.DIRT, 10),
                new ItemStack(Items.SHULKER_BOX));
        var intoEmptyBundle = PortableTransfer.planIntoBundle(
                mixedSource, BundleContents.EMPTY, Fraction.ONE, true, false, true).orElseThrow();
        check(intoEmptyBundle.outcome() == Outcome.TRANSFERRED, "Dump all fills empty bundle with allowed items");
        same(intoEmptyBundle.sourceSlots().get(2), new ItemStack(Items.SHULKER_BOX),
                "Dump all keeps un-bundleable item in source");
        check(BundleStacks.totalCount(intoEmptyBundle.receiver())
                        == ContainerSlots.totalCount(mixedSource) - ContainerSlots.totalCount(intoEmptyBundle.sourceSlots()),
                "Dump all into empty bundle conserves items");

        BundleContents partialReceiver = bundle(new ItemStack(Items.COBBLESTONE, 50));
        var partialBundle = PortableTransfer.planIntoBundle(
                List.of(new ItemStack(Items.DIRT, 20)), partialReceiver, Fraction.ONE, true, false, true).orElseThrow();
        check(partialBundle.outcome() == Outcome.PARTIAL, "Dump all into bundle stops at weight limit");
        same(partialBundle.sourceSlots().getFirst(), new ItemStack(Items.DIRT, 6), "Dump all leaves overflow in source");
        check(BundleStacks.totalCount(partialBundle.receiver()) == 64, "Dump all fills bundle to capacity");

        var fullBundle = PortableTransfer.planIntoBundle(
                List.of(new ItemStack(Items.DIRT, 4)), bundle(new ItemStack(Items.STONE, 64)),
                Fraction.ONE, true, false, true).orElseThrow();
        check(fullBundle.outcome() == Outcome.NO_SPACE, "Dump all into full bundle reports NO_SPACE");

        var blockedBundle = PortableTransfer.planIntoBundle(
                List.of(new ItemStack(Items.SHULKER_BOX)), BundleContents.EMPTY,
                Fraction.getFraction(4, 1), true, false, true).orElseThrow();
        check(blockedBundle.outcome() == Outcome.NOTHING_MATCHED,
                "Dump all into bundle rejects only un-bundleable items");

        // Dump all into empty and non-empty slots (respecting mayPlace and topping up identical stacks).
        List<ItemStack> emptySlots = List.of(ItemStack.EMPTY, ItemStack.EMPTY, ItemStack.EMPTY);
        var intoEmptySlots = PortableTransfer.planIntoSlots(
                mixedSource, emptySlots, 64, stack -> !stack.is(Items.SHULKER_BOX), true, false, true).orElseThrow();
        check(intoEmptySlots.outcome() == Outcome.TRANSFERRED, "Dump all fills empty container slots");
        same(intoEmptySlots.receiverSlots().get(0), new ItemStack(Items.STONE, 20), "Dump all places first item");
        same(intoEmptySlots.receiverSlots().get(1), new ItemStack(Items.DIRT, 10), "Dump all places second item");
        same(intoEmptySlots.sourceSlots().get(2), new ItemStack(Items.SHULKER_BOX),
                "Dump all into slots respects mayPlace");
        check(ContainerSlots.totalCount(mixedSource) - ContainerSlots.totalCount(intoEmptySlots.sourceSlots())
                        == ContainerSlots.totalCount(intoEmptySlots.receiverSlots()),
                "Dump all into empty slots conserves items");

        List<ItemStack> nonEmptySlots = List.of(
                new ItemStack(Items.COBBLESTONE, 5),
                new ItemStack(Items.STONE, 50),
                ItemStack.EMPTY);
        var topUpSlots = PortableTransfer.planIntoSlots(
                List.of(new ItemStack(Items.STONE, 20), new ItemStack(Items.DIRT, 4)),
                nonEmptySlots, 64, stack -> true, true, false, true).orElseThrow();
        check(topUpSlots.outcome() == Outcome.PARTIAL, "Dump all into slots reports PARTIAL when space runs out");
        same(topUpSlots.receiverSlots().get(1), new ItemStack(Items.STONE, 64), "Dump all tops up matching stack first");
        same(topUpSlots.receiverSlots().get(2), new ItemStack(Items.STONE, 6), "Dump all fills remaining empty slot");
        same(topUpSlots.sourceSlots().get(1), new ItemStack(Items.DIRT, 4), "Dump all leaves items that do not fit");
        check(ContainerSlots.totalCount(nonEmptySlots) + 24
                        == ContainerSlots.totalCount(topUpSlots.receiverSlots())
                        + ContainerSlots.totalCount(topUpSlots.sourceSlots()),
                "Dump all into non-empty slots conserves items");

        var fullSlots = PortableTransfer.planIntoSlots(
                List.of(new ItemStack(Items.DIRT, 4)),
                List.of(new ItemStack(Items.STONE, 64)), 64, stack -> true, true, false, true).orElseThrow();
        check(fullSlots.outcome() == Outcome.NO_SPACE, "Dump all into full slots reports NO_SPACE");
    }

    private static void emptyReceiverWithBadgeSeed() {
        List<ItemStack> source = List.of(
                new ItemStack(Items.STONE, 10),
                new ItemStack(Items.DIRT, 4),
                new ItemStack(Items.SHULKER_BOX));
        var intoEmptyBundle = PortableTransfer.planIntoBundle(
                source, BundleContents.EMPTY, Fraction.ONE, true, true, false, new ItemStack(Items.STONE))
                .orElseThrow();
        check(intoEmptyBundle.outcome() == Outcome.TRANSFERRED,
                "Empty bundle receiver gathers matching badge seed from portable source");
        check(BundleStacks.totalCount(intoEmptyBundle.receiver())
                        == ContainerSlots.totalCount(source) - ContainerSlots.totalCount(intoEmptyBundle.sourceSlots())
                        && BundleStacks.totalCount(intoEmptyBundle.receiver()) == 10,
                "Empty bundle portable seed transfer conserves items without duplicating seed");
        same(intoEmptyBundle.sourceSlots().get(1), new ItemStack(Items.DIRT, 4),
                "Unmatched item stays in portable source");

        var intoNonEmptyBundle = PortableTransfer.planIntoBundle(
                source, bundle(new ItemStack(Items.COBBLESTONE, 1)), Fraction.ONE, true, true, false,
                new ItemStack(Items.STONE)).orElseThrow();
        check(intoNonEmptyBundle.outcome() == Outcome.NOTHING_MATCHED,
                "Non-empty bundle receiver ignores badge seed");

        List<ItemStack> emptySlots = List.of(ItemStack.EMPTY, ItemStack.EMPTY);
        var intoEmptySlots = PortableTransfer.planIntoSlots(
                source, emptySlots, 64, stack -> !stack.is(Items.SHULKER_BOX), true, true, false,
                new ItemStack(Items.STONE)).orElseThrow();
        check(intoEmptySlots.outcome() == Outcome.TRANSFERRED,
                "Empty container receiver gathers matching badge seed from portable source");
        check(ContainerSlots.totalCount(intoEmptySlots.receiverSlots())
                        == ContainerSlots.totalCount(source) - ContainerSlots.totalCount(intoEmptySlots.sourceSlots())
                        && ContainerSlots.totalCount(intoEmptySlots.receiverSlots()) == 10,
                "Empty container portable seed transfer conserves items without duplicating seed");

        var blockedSlots = PortableTransfer.planIntoSlots(
                source, emptySlots, 64, stack -> !stack.is(Items.SHULKER_BOX), true, true, false,
                new ItemStack(Items.SHULKER_BOX)).orElseThrow();
        check(blockedSlots.outcome() == Outcome.NOTHING_MATCHED,
                "Empty container receiver seed respects mayPlace");

        var intoNonEmptySlots = PortableTransfer.planIntoSlots(
                source, List.of(new ItemStack(Items.COBBLESTONE, 1), ItemStack.EMPTY), 64, stack -> true, true, true,
                false, new ItemStack(Items.STONE)).orElseThrow();
        check(intoNonEmptySlots.outcome() == Outcome.NOTHING_MATCHED,
                "Non-empty container receiver ignores badge seed");
    }

    private static void invalidSourceRejected() {
        BundleContents overstackedBundle = bundle(new ItemStack(Items.DIAMOND_SWORD, 3));
        check(PortableTransfer.readBundle(overstackedBundle).isEmpty(),
                "readBundle rejects overstacked template");
        ItemContainerContents overstackedContainer = ItemContainerContents.fromItems(
                List.of(new ItemStack(Items.DIAMOND_SWORD, 3)));
        check(PortableTransfer.readContainer(overstackedContainer, 9).isEmpty(),
                "readContainer rejects overstacked template");
        check(PortableTransfer.readBundle(null).isEmpty(), "readBundle rejects null contents");
    }

    private static void requestCodec() {
        var registry = RegistryAccess.fromRegistryOfRegistries(BuiltInRegistries.REGISTRY);
        var hashOps = registry.createSerializationContext(HashOps.CRC32C_INSTANCE);
        HashedPatchMap.HashGenerator hasher = value -> value.encodeValue(hashOps).getOrThrow().asInt();
        ItemStack carried = new ItemStack(Items.BUNDLE);
        carried.set(DataComponents.BUNDLE_CONTENTS, bundle(new ItemStack(Items.STONE, 3)));
        ItemStack target = new ItemStack(Items.SHULKER_BOX);
        target.set(DataComponents.CONTAINER, ItemContainerContents.fromItems(List.of(new ItemStack(Items.STONE, 4))));
        var buffer = new RegistryFriendlyByteBuf(Unpooled.buffer(), registry);
        try {
            for (boolean dump : List.of(false, true)) {
                var request = new PortableTransferRequest(7, 2, 3, 14, dump,
                        HashedStack.create(carried, hasher), HashedStack.create(target, hasher), !dump);
                PortableTransferRequest.STREAM_CODEC.encode(buffer, request);
                var decoded = PortableTransferRequest.STREAM_CODEC.decode(buffer);
                check(decoded.equals(request), "Portable transfer request round trip");
                check(decoded.carried().matches(carried, hasher) && decoded.target().matches(target, hasher),
                        "Portable transfer digests match current endpoints");
                ItemStack changedCarried = carried.copy();
                changedCarried.set(DataComponents.BUNDLE_CONTENTS, bundle(new ItemStack(Items.STONE, 2)));
                check(!decoded.carried().matches(changedCarried, hasher), "Changed carried digest rejected");
                ItemStack changedTarget = target.copy();
                changedTarget.set(DataComponents.CONTAINER,
                        ItemContainerContents.fromItems(List.of(new ItemStack(Items.STONE, 5))));
                check(!decoded.target().matches(changedTarget, hasher), "Changed target digest rejected");
            }
            for (boolean dumpAll : List.of(false, true)) {
                var deposit = new PortableDepositRequest(9, 4, 5, 16,
                        HashedStack.create(carried, hasher), HashedStack.create(target, hasher), true, dumpAll);
                PortableDepositRequest.STREAM_CODEC.encode(buffer, deposit);
                var decoded = PortableDepositRequest.STREAM_CODEC.decode(buffer);
                check(decoded.equals(deposit), "Portable deposit request round trip");
                check(decoded.carried().matches(carried, hasher) && decoded.target().matches(target, hasher),
                        "Portable deposit digests match current endpoints");
                ItemStack changedTarget = target.copy();
                changedTarget.set(DataComponents.CONTAINER, ItemContainerContents.EMPTY);
                check(!decoded.target().matches(changedTarget, hasher), "Changed deposit target digest rejected");
            }
        } finally {
            buffer.release();
        }
    }

    private static BundleContents bundle(ItemStack... items) {
        return new BundleContents(Arrays.stream(items).map(ItemStackTemplate::fromNonEmptyStack).toList());
    }

    private static ItemStack stew(net.minecraft.core.Holder<net.minecraft.world.effect.MobEffect> effect, int duration) {
        ItemStack stack = new ItemStack(Items.SUSPICIOUS_STEW);
        stack.set(DataComponents.SUSPICIOUS_STEW_EFFECTS,
                new SuspiciousStewEffects(List.of(new SuspiciousStewEffects.Entry(effect, duration))));
        return stack;
    }
}
