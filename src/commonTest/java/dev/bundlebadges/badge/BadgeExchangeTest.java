package dev.bundlebadges.badge;

import static dev.bundlebadges.test.TestSupport.check;
import static dev.bundlebadges.test.TestSupport.same;

import com.mojang.serialization.JsonOps;
import dev.bundlebadges.network.BadgeRequest;
import dev.bundlebadges.network.BadgeRetrieveRequest;
import io.netty.buffer.Unpooled;
import io.netty.handler.codec.DecoderException;
import io.netty.handler.codec.EncoderException;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ItemStackTemplate;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.TransmuteRecipe;

public final class BadgeExchangeTest {
    private BadgeExchangeTest() {
    }

    public static void run() {
        badgeTargets();
        settingAndRemoving();
        replacing();
        inventoryReturns();
        fullInventory();
        metadataAndCodecs();
        contentsAndRequest();
        badgeRestrictions();
        forceRetrieve();
    }

    private static void badgeTargets() {
        check(BadgeTarget.is(new ItemStack(Items.BUNDLE)), "Vanilla bundles are badge targets");
        check(BadgeTarget.is(new ItemStack(Items.DYED_BUNDLE.red())), "Dyed vanilla bundles are badge targets");
        check(BadgeTarget.is(new ItemStack(Items.SHULKER_BOX)), "Undyed shulker box is a badge target");
        for (var item : Items.DYED_SHULKER_BOX.asList()) {
            check(BadgeTarget.is(new ItemStack(item)), "Every dyed vanilla shulker box is a badge target");
        }
        check(!BadgeTarget.is(new ItemStack(Items.STONE)), "Ordinary item is not a badge target");

        ItemStack badge = new ItemStack(Items.DIAMOND);
        for (var item : List.of(Items.SHULKER_BOX, Items.DYED_SHULKER_BOX.red())) {
            ItemStack shulker = new ItemStack(item);
            var set = plan(shulker, badge, List.of(), -1);
            check(set.carried().isEmpty(), "Setting consumes one badge on each shulker type");
            same(set.target().get(BadgeData.COMPONENT).create(), badge, "Shulker stores badge");
            var removal = plan(set.target(), ItemStack.EMPTY, List.of(), -1);
            same(removal.carried(), badge, "Shulker badge is retrievable");
            check(removal.target().get(BadgeData.COMPONENT) == null, "Retrieving clears shulker badge");
        }

        ItemStack marked = plan(new ItemStack(Items.SHULKER_BOX), badge, List.of(), -1).target();
        var replacement = plan(marked.copyWithCount(1), new ItemStack(Items.EMERALD), List.of(), -1);
        same(replacement.carried(), new ItemStack(Items.DIAMOND), "Replacing shulker badge returns previous item");
        same(replacement.target().get(BadgeData.COMPONENT).create(), new ItemStack(Items.EMERALD),
                "Replacement badge is stored");
    }

    private static void settingAndRemoving() {
        ItemStack bundle = new ItemStack(Items.BUNDLE);
        ItemStack cursor = new ItemStack(Items.DIAMOND, 12);
        var plan = plan(bundle, cursor, List.of(), -1);
        check(plan.carried().getCount() == 11, "Setting consumes exactly one item");
        same(plan.target().get(BadgeData.COMPONENT).create(), new ItemStack(Items.DIAMOND), "Stored badge");
        check(bundle.get(BadgeData.COMPONENT) == null && cursor.getCount() == 12, "Planning leaves inputs unchanged");
        var removal = plan(plan.target(), ItemStack.EMPTY, List.of(), -1);
        check(removal.target().get(BadgeData.COMPONENT) == null, "Removing clears component");
        same(removal.carried(), new ItemStack(Items.DIAMOND), "Removing returns badge to cursor");
        var empty = plan(bundle, ItemStack.EMPTY, List.of(), -1);
        same(empty.target(), bundle, "Removing absent badge is harmless");
        check(empty.carried().isEmpty(), "Removing absent badge creates nothing");
        check(BadgeExchange.plan(new ItemStack(Items.STONE), cursor, List.of(), -1).isEmpty(), "Non-bundle refused");
    }

    private static void replacing() {
        ItemStack bundle = badged(new ItemStack(Items.DIAMOND));
        var single = plan(bundle, new ItemStack(Items.EMERALD), List.of(), -1);
        same(single.carried(), new ItemStack(Items.DIAMOND), "Single replacement returns old badge to cursor");
        same(single.target().get(BadgeData.COMPONENT).create(), new ItemStack(Items.EMERALD), "Replacement stored");
        var merge = plan(bundle, new ItemStack(Items.DIAMOND, 64), List.of(), -1);
        check(merge.carried().getCount() == 64 && merge.target().get(BadgeData.COMPONENT) != null,
                "Full stack of matching item keeps badge and count unchanged");
        List<ItemStack> full = List.of(new ItemStack(Items.STONE, 64));
        var retrieveOne = plan(bundle, new ItemStack(Items.DIAMOND, 1), full, -1);
        check(retrieveOne.target().get(BadgeData.COMPONENT) == null && retrieveOne.carried().getCount() == 2,
                "Single matching stackable item retrieves badge into cursor even when full");
        var retrieveAlmostFull = plan(bundle, new ItemStack(Items.DIAMOND, 63), full, -1);
        check(retrieveAlmostFull.target().get(BadgeData.COMPONENT) == null
                        && retrieveAlmostFull.carried().getCount() == 64,
                "Below-max matching stack retrieves badge to fill the stack");
        ItemStack pearlBundle = badged(new ItemStack(Items.ENDER_PEARL));
        var retrievePearl = plan(pearlBundle, new ItemStack(Items.ENDER_PEARL, 15), full, -1);
        check(retrievePearl.target().get(BadgeData.COMPONENT) == null && retrievePearl.carried().getCount() == 16,
                "Custom max stack size of 16 merges on retrieve");
        ItemStack sword = new ItemStack(Items.DIAMOND_SWORD);
        ItemStack swordBundle = badged(sword);
        var unstackable = plan(swordBundle, sword.copy(), full, -1);
        check(unstackable.target().get(BadgeData.COMPONENT) != null && unstackable.carried().getCount() == 1,
                "Matching unstackable item at max stack size does not retrieve");
        ItemStack damagedSword = sword.copy();
        damagedSword.set(DataComponents.DAMAGE, 5);
        var diffComponent = plan(swordBundle, damagedSword, full, -1);
        same(diffComponent.carried(), sword, "Same item type with different damage still replaces badge");
        same(diffComponent.target().get(BadgeData.COMPONENT).create(), damagedSword,
                "Different-damage replacement stores new badge");
        ItemStack nested = badged(new ItemStack(Items.EMERALD));
        check(BadgeExchange.plan(new ItemStack(Items.BUNDLE), nested, List.of(), -1).isEmpty(),
                "An item carrying a badge cannot become a badge");
        ItemStack legacy = badged(nested);
        var removal = plan(legacy, ItemStack.EMPTY, List.of(), -1);
        same(removal.carried(), nested, "Existing nested badge can still be recovered");
    }

    private static void inventoryReturns() {
        ItemStack bundle = badged(new ItemStack(Items.DIAMOND));
        List<ItemStack> inventory = new ArrayList<>(List.of(new ItemStack(Items.DIAMOND, 63), ItemStack.EMPTY));
        var merged = plan(bundle, new ItemStack(Items.EMERALD, 20), inventory, -1);
        check(merged.carried().getCount() == 19, "Multi-item cursor deducts one");
        check(merged.inventory().get(0).getCount() == 64, "Old badge merges in inventory");
        check(inventory.get(0).getCount() == 63, "Inventory input not mutated");
        var empty = plan(bundle, new ItemStack(Items.EMERALD, 20), List.of(ItemStack.EMPTY), -1);
        same(empty.inventory().get(0), new ItemStack(Items.DIAMOND), "Old badge enters empty inventory slot");
        check(BadgeExchange.plan(bundle, new ItemStack(Items.EMERALD, 20), List.of(ItemStack.EMPTY), 0).isEmpty(),
                "Target inventory location excluded");
    }

    private static void fullInventory() {
        ItemStack bundle = badged(new ItemStack(Items.DIAMOND));
        ItemStack original = bundle.copy();
        ItemStack cursor = new ItemStack(Items.EMERALD, 32);
        List<ItemStack> full = List.of(new ItemStack(Items.STONE, 64));
        check(BadgeExchange.plan(bundle, cursor, full, -1).isEmpty(), "Full inventory refuses replacement");
        same(bundle, original, "Rejected replacement preserves target");
        check(cursor.getCount() == 32 && full.get(0).getCount() == 64, "Rejected replacement preserves cursor and inventory");
        var single = plan(bundle, new ItemStack(Items.EMERALD), full, -1);
        same(single.carried(), new ItemStack(Items.DIAMOND), "Full inventory still permits single-item swap");
    }

    private static void metadataAndCodecs() {
        ItemStack sword = new ItemStack(Items.DIAMOND_SWORD);
        sword.set(DataComponents.CUSTOM_NAME, Component.literal("Test badge"));
        sword.set(DataComponents.DAMAGE, 17);
        ItemStack bundle = badged(sword);
        var removal = plan(bundle, ItemStack.EMPTY, List.of(), -1);
        same(removal.carried(), sword, "Name and damage preserved");
        var registry = RegistryAccess.fromRegistryOfRegistries(BuiltInRegistries.REGISTRY);
        var ops = registry.createSerializationContext(JsonOps.INSTANCE);
        var template = bundle.get(BadgeData.COMPONENT);
        var encoded = BadgeData.CODEC.encodeStart(ops, template).getOrThrow();
        same(BadgeData.CODEC.parse(ops, encoded).getOrThrow().create(), sword, "Persistent codec round trip");
        var buffer = new RegistryFriendlyByteBuf(Unpooled.buffer(), registry);
        try {
            BadgeData.STREAM_CODEC.encode(buffer, template);
            same(BadgeData.STREAM_CODEC.decode(buffer).create(), sword, "Network codec round trip");
        } finally {
            buffer.release();
        }
        check(BadgeData.CODEC.encodeStart(ops, template.withCount(2)).error().isPresent(), "Persistent codec rejects count two");
        ItemStack upgraded = TransmuteRecipe.createWithOriginalComponents(
                ItemStackTemplate.fromNonEmptyStack(new ItemStack(Items.DYED_BUNDLE.red())), bundle);
        same(upgraded.get(BadgeData.COMPONENT).create(), sword, "Transmute recipe preserves badge");
        var whole = ItemStack.CODEC.encodeStart(ops, bundle).getOrThrow();
        same(ItemStack.CODEC.parse(ops, whole).getOrThrow(), bundle, "Complete bundle serialization retains badge");
    }

    private static void contentsAndRequest() {
        ItemStack bundle = new ItemStack(Items.BUNDLE);
        var contents = new net.minecraft.world.item.component.BundleContents(List.of(
                ItemStackTemplate.fromNonEmptyStack(new ItemStack(Items.STONE, 16))));
        bundle.set(DataComponents.BUNDLE_CONTENTS, contents);
        var exchange = plan(bundle, new ItemStack(Items.DIAMOND, 5), List.of(), -1);
        check(exchange.target().get(DataComponents.BUNDLE_CONTENTS).equals(contents), "Bundle contents untouched");
        check(exchange.carried().getCount() + exchange.target().get(BadgeData.COMPONENT).count() == 5,
                "Setting conserves total marker count");
        var registry = RegistryAccess.fromRegistryOfRegistries(BuiltInRegistries.REGISTRY);
        var hashOps = registry.createSerializationContext(net.minecraft.util.HashOps.CRC32C_INSTANCE);
        net.minecraft.network.HashedPatchMap.HashGenerator hasher = value -> value.encodeValue(hashOps).getOrThrow().asInt();
        var target = net.minecraft.network.HashedStack.create(exchange.target(), hasher);
        var carried = net.minecraft.network.HashedStack.create(exchange.carried(), hasher);
        var request = new BadgeRequest(1, 0, 2, 9, target, carried);
        var buffer = new RegistryFriendlyByteBuf(Unpooled.buffer(), registry);
        try {
            BadgeRequest.STREAM_CODEC.encode(buffer, request);
            var decoded = BadgeRequest.STREAM_CODEC.decode(buffer);
            check(decoded.equals(request), "Request network round trip");
            check(decoded.target().matches(exchange.target(), hasher), "Current target digest accepted");
            check(!decoded.carried().matches(new ItemStack(Items.DIAMOND, 3), hasher), "Changed cursor digest rejected");
            ItemStack changed = exchange.target().copy();
            changed.remove(BadgeData.COMPONENT);
            check(!decoded.target().matches(changed, hasher), "Changed badge digest rejected");
            buffer.clear();
            ItemStackTemplate invalid = ItemStackTemplate.fromNonEmptyStack(new ItemStack(Items.DIAMOND, 2));
            boolean rejected = false;
            try {
                BadgeData.STREAM_CODEC.encode(buffer, invalid);
            } catch (EncoderException expected) {
                rejected = true;
            }
            check(rejected, "Network encoding rejects invalid badge count");
            buffer.clear();
            ItemStackTemplate.STREAM_CODEC.encode(buffer, invalid);
            rejected = false;
            try {
                BadgeData.STREAM_CODEC.decode(buffer);
            } catch (DecoderException expected) {
                rejected = true;
            }
            check(rejected, "Network decoding rejects invalid badge count");
        } finally {
            buffer.release();
        }
    }

    private static void badgeRestrictions() {
        ItemStack target = badged(new ItemStack(Items.DIAMOND));
        ItemStack original = target.copy();
        ItemStack emptyBundle = new ItemStack(Items.BUNDLE);
        check(BadgeData.canUseAsBadge(emptyBundle) && BadgeData.badgeRejectionError(emptyBundle).isEmpty(),
                "Empty bundle accepted");
        same(plan(target, emptyBundle, List.of(), -1).target().get(BadgeData.COMPONENT).create(),
                emptyBundle, "Empty bundle can replace badge");
        ItemStack fullBundle = new ItemStack(Items.BUNDLE);
        fullBundle.set(DataComponents.BUNDLE_CONTENTS, new net.minecraft.world.item.component.BundleContents(
                List.of(ItemStackTemplate.fromNonEmptyStack(new ItemStack(Items.STONE)))));
        ItemStack fullBundleBefore = fullBundle.copy();
        check(!BadgeData.canUseAsBadge(fullBundle)
                        && BadgeData.badgeRejectionError(fullBundle).equals(BadgeData.INVALID_BADGE_NON_EMPTY),
                "Non-empty bundle rejected as non-empty");
        check(BadgeExchange.plan(target, fullBundle, List.of(ItemStack.EMPTY), -1).isEmpty(),
                "Non-empty bundle rejected before exchange");
        same(fullBundle, fullBundleBefore, "Rejected container retains contents");
        same(target, original, "Rejected container leaves previous badge untouched");
        ItemStack emptyShulker = new ItemStack(Items.SHULKER_BOX);
        check(!BadgeData.canUseAsBadge(emptyShulker)
                        && BadgeData.badgeRejectionError(emptyShulker).equals(BadgeData.INVALID_BADGE),
                "Item that cannot enter containers rejected even when empty");
        check(BadgeExchange.plan(target, emptyShulker, List.of(), -1).isEmpty(),
                "Item that cannot enter containers rejected before exchange");
        ItemStack emptyChest = new ItemStack(Items.CHEST);
        emptyChest.set(DataComponents.CONTAINER,
                net.minecraft.world.item.component.ItemContainerContents.fromItems(List.of(ItemStack.EMPTY, ItemStack.EMPTY)));
        check(BadgeData.canUseAsBadge(emptyChest) && BadgeData.badgeRejectionError(emptyChest).isEmpty(),
                "Empty container component accepted");
        same(plan(target, emptyChest, List.of(), -1).target().get(BadgeData.COMPONENT).create(),
                emptyChest, "Empty container can replace badge");
        ItemStack fullChest = emptyChest.copy();
        fullChest.set(DataComponents.CONTAINER,
                net.minecraft.world.item.component.ItemContainerContents.fromItems(List.of(ItemStack.EMPTY, new ItemStack(Items.STONE))));
        check(!BadgeData.canUseAsBadge(fullChest)
                        && BadgeData.badgeRejectionError(fullChest).equals(BadgeData.INVALID_BADGE_NON_EMPTY),
                "Occupied non-first container slot rejected as non-empty");
        check(BadgeExchange.plan(target, fullChest, List.of(ItemStack.EMPTY), -1).isEmpty(),
                "Non-empty container rejected before exchange");
        ItemStack fullShulker = new ItemStack(Items.SHULKER_BOX);
        fullShulker.set(DataComponents.CONTAINER, fullChest.get(DataComponents.CONTAINER));
        check(BadgeData.badgeRejectionError(fullShulker).equals(BadgeData.INVALID_BADGE),
                "Filled shulker reports unplaceable item before non-empty");
        ItemStack badgedShulker = emptyShulker.copy();
        badgedShulker.set(BadgeData.COMPONENT, ItemStackTemplate.fromNonEmptyStack(new ItemStack(Items.DIAMOND)));
        check(BadgeData.badgeRejectionError(badgedShulker).equals(BadgeData.INVALID_BADGE),
                "Badged shulker reports unplaceable item before nested badge");
        ItemStack legacy = badged(fullShulker);
        same(plan(legacy, ItemStack.EMPTY, List.of(), -1).carried(), fullShulker,
                "Existing ineligible badge can still be recovered");
        ItemStack markedItem = new ItemStack(Items.STONE);
        markedItem.set(BadgeData.COMPONENT, ItemStackTemplate.fromNonEmptyStack(new ItemStack(Items.DIAMOND)));
        check(!BadgeData.canUseAsBadge(markedItem)
                        && BadgeData.badgeRejectionError(markedItem).equals(BadgeData.INVALID_BADGE_NESTED),
                "Badge component rejected on any item type as nested");
        check(BadgeData.badgeRejectionError(target).equals(BadgeData.INVALID_BADGE_NESTED),
                "Badged bundle rejected as nested");
        ItemStack stacked = target.copyWithCount(2);
        check(BadgeExchange.plan(stacked, new ItemStack(Items.EMERALD), List.of(), -1).isEmpty(),
                "Stacked target cannot be assigned a badge");
        check(BadgeExchange.plan(stacked, ItemStack.EMPTY, List.of(), -1).isEmpty(),
                "Stacked target cannot return a badge");
        check(stacked.getCount() == 2 && ItemStack.matches(stacked.get(BadgeData.COMPONENT).create(), new ItemStack(Items.DIAMOND)),
                "Rejected stacked target is unchanged");
    }

    private static void forceRetrieve() {
        ItemStack diamond = new ItemStack(Items.DIAMOND);
        ItemStack bundle = badged(diamond);
        ItemStack pickaxe = new ItemStack(Items.DIAMOND_PICKAXE);
        ItemStack filledShulker = new ItemStack(Items.SHULKER_BOX);
        filledShulker.set(DataComponents.CONTAINER,
                net.minecraft.world.item.component.ItemContainerContents.fromItems(List.of(new ItemStack(Items.STONE))));

        // Unrelated or ineligible cursor item is untouched; badge goes to inventory (merge or empty slot)
        var intoEmpty = BadgeExchange.planRetrieve(bundle, pickaxe, List.of(ItemStack.EMPTY), -1).orElseThrow();
        check(intoEmpty.target().get(BadgeData.COMPONENT) == null, "Force retrieve clears badge");
        same(intoEmpty.carried(), pickaxe, "Force retrieve leaves unrelated cursor untouched");
        same(intoEmpty.inventory().getFirst(), diamond, "Force retrieve places badge in empty inventory slot");

        var intoMerge = BadgeExchange.planRetrieve(bundle, filledShulker,
                List.of(new ItemStack(Items.DIAMOND, 10)), -1).orElseThrow();
        same(intoMerge.carried(), filledShulker, "Force retrieve ignores ineligible cursor item");
        check(intoMerge.inventory().getFirst().getCount() == 11, "Force retrieve merges into matching inventory stack");

        // Empty cursor goes to inventory when space exists, falls back to cursor when inventory is full
        var emptyToInv = BadgeExchange.planRetrieve(bundle, ItemStack.EMPTY, List.of(ItemStack.EMPTY), -1).orElseThrow();
        check(emptyToInv.carried().isEmpty(), "Empty-cursor force retrieve prefers inventory");
        same(emptyToInv.inventory().getFirst(), diamond, "Empty-cursor force retrieve writes badge to inventory");

        List<ItemStack> full = List.of(new ItemStack(Items.STONE, 64));
        var emptyFallback = BadgeExchange.planRetrieve(bundle, ItemStack.EMPTY, full, -1).orElseThrow();
        same(emptyFallback.carried(), diamond, "Full inventory falls back to returning badge to empty cursor");

        var matchFallback = BadgeExchange.planRetrieve(bundle, new ItemStack(Items.DIAMOND, 5), full, -1).orElseThrow();
        check(matchFallback.carried().getCount() == 6,
                "Full inventory falls back to merging badge into matching cursor stack");

        // Full inventory + non-matching cursor rejects cleanly without mutation
        ItemStack before = bundle.copy();
        check(BadgeExchange.planRetrieve(bundle, pickaxe, full, -1).isEmpty(),
                "Full inventory with non-matching cursor rejects force retrieve");
        same(bundle, before, "Rejected force retrieve preserves target");
        check(full.getFirst().getCount() == 64, "Rejected force retrieve preserves inventory");

        // Excluded slot (target in player inventory) is skipped
        check(BadgeExchange.planRetrieve(bundle, pickaxe, List.of(ItemStack.EMPTY), 0).isEmpty(),
                "Force retrieve skips excluded target slot in inventory");

        // Unbadged target is a harmless no-op
        ItemStack plain = new ItemStack(Items.BUNDLE);
        var noop = BadgeExchange.planRetrieve(plain, pickaxe, full, -1).orElseThrow();
        same(noop.target(), plain, "Force retrieve on unbadged target leaves target unchanged");
        same(noop.carried(), pickaxe, "Force retrieve on unbadged target leaves cursor unchanged");

        // Network round-trip for BadgeRetrieveRequest
        var registry = RegistryAccess.fromRegistryOfRegistries(BuiltInRegistries.REGISTRY);
        var hashOps = registry.createSerializationContext(net.minecraft.util.HashOps.CRC32C_INSTANCE);
        net.minecraft.network.HashedPatchMap.HashGenerator hasher = value -> value.encodeValue(hashOps).getOrThrow().asInt();
        var request = new BadgeRetrieveRequest(7, 0, 3, 12,
                net.minecraft.network.HashedStack.create(bundle, hasher),
                net.minecraft.network.HashedStack.create(pickaxe, hasher));
        var buffer = new RegistryFriendlyByteBuf(Unpooled.buffer(), registry);
        try {
            BadgeRetrieveRequest.STREAM_CODEC.encode(buffer, request);
            check(BadgeRetrieveRequest.STREAM_CODEC.decode(buffer).equals(request),
                    "BadgeRetrieveRequest network round trip");
        } finally {
            buffer.release();
        }
    }

    private static ItemStack badged(ItemStack badge) {
        ItemStack bundle = new ItemStack(Items.BUNDLE);
        bundle.set(BadgeData.COMPONENT, ItemStackTemplate.fromNonEmptyStack(badge.copyWithCount(1)));
        return bundle;
    }

    private static BadgeExchange.Plan plan(ItemStack bundle, ItemStack cursor, List<ItemStack> inventory, int excluded) {
        return BadgeExchange.plan(bundle, cursor, inventory, excluded).orElseThrow(() -> new AssertionError("Expected successful exchange"));
    }
}
