package dev.bundlebadges.badge;

import static dev.bundlebadges.test.TestSupport.check;
import static dev.bundlebadges.test.TestSupport.same;

import dev.bundlebadges.network.ShulkerPlacementPreference;
import io.netty.buffer.Unpooled;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.util.ProblemReporter;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ItemStackTemplate;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.component.ItemContainerContents;
import net.minecraft.world.item.crafting.TransmuteRecipe;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.ShulkerBoxBlockEntity;
import net.minecraft.world.level.storage.TagValueInput;
import net.minecraft.world.level.storage.TagValueOutput;

public final class ShulkerBadgeTest {
    private ShulkerBadgeTest() {
    }

    public static void run() {
        for (Item item : List.of(Items.SHULKER_BOX, Items.DYED_SHULKER_BOX.red())) {
            exchanges(item);
            persistence(item);
        }
        dropBoundaries();
        placementAndSync();
        worldExchanges();
    }

    private static ItemStack marker() {
        ItemStack badge = new ItemStack(Items.DIAMOND_SWORD);
        badge.set(DataComponents.CUSTOM_NAME, Component.literal("Badge sword"));
        badge.set(DataComponents.DAMAGE, 17);
        return badge;
    }

    private static ItemStack filled(Item item) {
        ItemStack stack = new ItemStack(item);
        stack.set(DataComponents.CUSTOM_NAME, Component.literal("Storage"));
        stack.set(DataComponents.CONTAINER, ItemContainerContents.fromItems(
                List.of(ItemStack.EMPTY, new ItemStack(Items.STONE, 32))));
        return stack;
    }

    private static void exchanges(Item item) {
        ItemStack original = filled(item);
        ItemStack before = original.copy();
        ItemStack badge = marker();
        var set = BadgeExchange.plan(original, badge, List.of(), -1).orElseThrow();
        same(original, before, "Planning leaves filled shulker unchanged");
        same(set.target().get(BadgeData.COMPONENT).create(), badge, "Badge metadata retained");
        check(set.carried().isEmpty(), "Setting conserves one marker");
        check(set.target().get(DataComponents.CONTAINER).equals(before.get(DataComponents.CONTAINER)),
                "Setting preserves shulker contents");
        check(set.target().getHoverName().equals(before.getHoverName()), "Setting preserves shulker name");
        var full = List.of(new ItemStack(Items.STONE, 64));
        ItemStack cursor = new ItemStack(Items.EMERALD, 12);
        ItemStack markedBefore = set.target().copy();
        check(BadgeExchange.plan(set.target(), cursor, full, -1).isEmpty(), "Full inventory rejects replacement");
        same(set.target(), markedBefore, "Rejected replacement preserves target");
        check(cursor.getCount() == 12 && full.getFirst().getCount() == 64, "Rejected replacement preserves items");
        var swap = BadgeExchange.plan(set.target(), new ItemStack(Items.EMERALD), full, -1).orElseThrow();
        same(swap.carried(), badge, "Single replacement returns old badge with full inventory");
        var inventoryReturn = BadgeExchange.plan(set.target(), cursor, List.of(ItemStack.EMPTY), -1).orElseThrow();
        same(inventoryReturn.inventory().getFirst(), badge, "Multi-item replacement returns old badge to inventory");
        check(inventoryReturn.carried().getCount() == 11, "Multi-item replacement consumes exactly one");
        var remove = BadgeExchange.plan(set.target(), ItemStack.EMPTY, List.of(), -1).orElseThrow();
        same(remove.carried(), badge, "Removal preserves badge metadata");
        same(remove.target(), before, "Removal restores original target");
        check(BadgeExchange.plan(set.target().copyWithCount(2), ItemStack.EMPTY, full, -1).isEmpty(),
                "Stacked shulker cannot return duplicate badges");
        check(BadgeExchange.plan(original, filled(Items.SHULKER_BOX), full, -1).isEmpty(),
                "Filled container cannot become a shulker badge");
        check(BadgeExchange.plan(original, set.target(), full, -1).isEmpty(),
                "Badged item cannot become a shulker badge");
    }

    private static void persistence(Item item) {
        var registry = RegistryAccess.fromRegistryOfRegistries(BuiltInRegistries.REGISTRY);
        ItemStack source = BadgeExchange.plan(filled(item), marker(), List.of(), -1).orElseThrow().target();
        var state = ((BlockItem) item).getBlock().defaultBlockState();
        var placed = new ShulkerBoxBlockEntity(BlockPos.ZERO, state);
        placed.applyComponentsFromItemStack(source);
        same(placed.components().get(BadgeData.COMPONENT).create(), marker(), "Placement copies badge component");
        var tag = placed.saveWithFullMetadata(registry);
        var loaded = BlockEntity.loadStatic(BlockPos.ZERO, state, tag, registry);
        check(loaded instanceof ShulkerBoxBlockEntity, "Saved shulker reloads");
        same(loaded.components().get(BadgeData.COMPONENT).create(), marker(), "Saving and loading retains badge");
        check(loaded.collectComponents().get(DataComponents.CONTAINER).equals(source.get(DataComponents.CONTAINER)),
                "Saving and loading retains contents");
        check(loaded.collectComponents().get(DataComponents.CUSTOM_NAME).equals(source.get(DataComponents.CUSTOM_NAME)),
                "Saving and loading retains name");
        ItemStack drop = new ItemStack(item);
        // Vanilla loot copies these components, but omits custom components such as the badge.
        drop.set(DataComponents.CONTAINER, loaded.collectComponents().get(DataComponents.CONTAINER));
        drop.set(DataComponents.CUSTOM_NAME, loaded.collectComponents().get(DataComponents.CUSTOM_NAME));
        ShulkerBadgeDrops.copyBadge(loaded, List.of(drop));
        same(drop, source, "Dropped shulker restores badge without changing vanilla metadata");
        var dyed = TransmuteRecipe.createWithOriginalComponents(
                ItemStackTemplate.fromNonEmptyStack(new ItemStack(Items.DYED_SHULKER_BOX.red())), source);
        same(dyed.get(BadgeData.COMPONENT).create(), marker(), "Dye transmutation retains badge");
        check(dyed.get(DataComponents.CONTAINER).equals(source.get(DataComponents.CONTAINER)),
                "Dye transmutation retains contents");
    }

    private static void dropBoundaries() {
        var state = ((BlockItem) Items.SHULKER_BOX).getBlock().defaultBlockState();
        var entity = new ShulkerBoxBlockEntity(BlockPos.ZERO, state);
        ItemStack drop = new ItemStack(Items.SHULKER_BOX);
        ShulkerBadgeDrops.copyBadge(entity, List.of(drop));
        check(!drop.has(BadgeData.COMPONENT), "Unmarked shulker creates no badge");
        var source = BadgeExchange.plan(new ItemStack(Items.SHULKER_BOX), marker(), List.of(), -1).orElseThrow().target();
        entity.applyComponentsFromItemStack(source);
        ShulkerBadgeDrops.copyBadge(entity, List.of());
        ItemStack wrongColor = new ItemStack(Items.DYED_SHULKER_BOX.red());
        ItemStack unrelated = new ItemStack(Items.STONE);
        ShulkerBadgeDrops.copyBadge(entity, List.of(wrongColor, unrelated));
        check(!wrongColor.has(BadgeData.COMPONENT) && !unrelated.has(BadgeData.COMPONENT),
                "Unrelated drops are not marked");
        ItemStack first = new ItemStack(Items.SHULKER_BOX);
        ItemStack second = new ItemStack(Items.SHULKER_BOX);
        ShulkerBadgeDrops.copyBadge(entity, List.of(first, second));
        check(first.has(BadgeData.COMPONENT) && !second.has(BadgeData.COMPONENT),
                "At most one drop receives a badge");
        ShulkerBadgeDrops.copyBadge(entity, List.of(first, second));
        check(!second.has(BadgeData.COMPONENT), "Already marked primary drop does not mark another drop");
        ItemStack stacked = new ItemStack(Items.SHULKER_BOX, 2);
        ShulkerBadgeDrops.copyBadge(entity, List.of(stacked));
        check(!stacked.has(BadgeData.COMPONENT), "Custom stacked drops do not duplicate badges");
        ShulkerBadgeDrops.copyBadge(null, List.of(drop));
        check(!drop.has(BadgeData.COMPONENT), "Missing block entity creates no badge");
    }

    private static void placementAndSync() {
        for (Direction shulkerFacing : Direction.values()) {
            for (Direction nearestLooking : Direction.values()) {
                Direction preferred = nearestLooking.getOpposite();
                ShulkerBadgePlacement resolved = ShulkerBadgePlacement.resolve(
                        shulkerFacing, nearestLooking, Direction.UP);
                check(resolved.face() != shulkerFacing.getOpposite(),
                        "Badge face must never land on the bottom of the shulker box");
                Direction expected = preferred == shulkerFacing.getOpposite() ? shulkerFacing : preferred;
                check(resolved.face() == expected,
                        "Badge face follows nearest looking opposite unless it hits the bottom");
                check(resolved.facing() == Direction.NORTH,
                        "Non-horizontal facing normalizes to NORTH");
            }
        }
        for (Direction shulkerFacing : Direction.values()) {
            Direction bottom = shulkerFacing.getOpposite();
            ShulkerBadgePlacement clickedBottom = ShulkerBadgePlacement.forClickedFace(bottom, Direction.EAST);
            Direction expectedFacing = bottom.getAxis().isHorizontal() ? Direction.NORTH : Direction.EAST;
            check(clickedBottom.face() == bottom && clickedBottom.facing() == expectedFacing,
                    "Clicking the bottom face explicitly preserves the bottom face and normalizes facing");
            check(ShulkerBadgePlacement.effectiveFace(shulkerFacing, clickedBottom.face()) == bottom,
                    "Effective face honors an explicitly stored bottom face");
            check(ShulkerBadgePlacement.effectiveFace(shulkerFacing, null) == shulkerFacing,
                    "Missing stored face still falls back to the shulker lid face");
            for (Direction face : Direction.values()) {
                check(ShulkerBadgePlacement.isOnBase(shulkerFacing, face) == (face == bottom),
                        "Only the shulker bottom face counts as anchored to the stationary base");
            }
        }
        for (Direction facing : Direction.Plane.HORIZONTAL) {
            ShulkerBadgePlacement resolved = ShulkerBadgePlacement.resolve(Direction.UP, Direction.DOWN, facing);
            check(resolved.face() == Direction.UP && resolved.facing() == facing,
                    "Horizontal facing is preserved on resolve");
        }
        for (Direction shulkerFacing : Direction.values()) {
            for (Direction horizontalFacing : Direction.values()) {
                ShulkerBadgePlacement onLid = ShulkerBadgePlacement.onLid(shulkerFacing, horizontalFacing);
                Direction expectedFacing = shulkerFacing.getAxis().isHorizontal()
                        ? Direction.NORTH
                        : (horizontalFacing.getAxis().isHorizontal() ? horizontalFacing : Direction.NORTH);
                check(onLid.face() == shulkerFacing && onLid.facing() == expectedFacing,
                        "onLid always places on shulker lid and normalizes facing");
            }
        }

        var registry = RegistryAccess.fromRegistryOfRegistries(BuiltInRegistries.REGISTRY);
        var buffer = new RegistryFriendlyByteBuf(Unpooled.buffer(), registry);
        try {
            for (boolean placeOnLid : List.of(false, true)) {
                var preference = new ShulkerPlacementPreference(placeOnLid);
                ShulkerPlacementPreference.STREAM_CODEC.encode(buffer, preference);
                check(ShulkerPlacementPreference.STREAM_CODEC.decode(buffer).equals(preference),
                        "Shulker placement preference round-trips over network codec");
            }
        } finally {
            buffer.release();
        }
        ShulkerBadgePlacement horizontalA = new ShulkerBadgePlacement(Direction.EAST, Direction.WEST);
        ShulkerBadgePlacement horizontalB = ShulkerBadgePlacement.forClickedFace(Direction.EAST, Direction.SOUTH);
        check(horizontalA.facing() == Direction.NORTH && horizontalA.equals(horizontalB),
                "Horizontal faces normalize facing to NORTH so player angle does not cause spurious changes");
        TagValueOutput horizontalOutput = TagValueOutput.createWithContext(ProblemReporter.DISCARDING, registry);
        ShulkerBadgePlacement.save(horizontalOutput, horizontalA);
        CompoundTag horizontalTag = horizontalOutput.buildResult();
        check(horizontalTag.contains(ShulkerBadgePlacement.FACE_KEY)
                        && !horizontalTag.contains(ShulkerBadgePlacement.FACING_KEY),
                "Horizontal face save omits facing key");

        ShulkerBadgePlacement original = new ShulkerBadgePlacement(Direction.UP, Direction.WEST);
        TagValueOutput savedOutput = TagValueOutput.createWithContext(ProblemReporter.DISCARDING, registry);
        ShulkerBadgePlacement.save(savedOutput, original);
        CompoundTag savedTag = savedOutput.buildResult();
        check(savedTag.contains(ShulkerBadgePlacement.FACING_KEY), "Vertical face save includes facing key");
        ShulkerBadgePlacement loaded = ShulkerBadgePlacement.load(
                TagValueInput.create(ProblemReporter.DISCARDING, registry, savedTag));
        check(original.equals(loaded), "Placement round-trips through ValueOutput/ValueInput");
        check(ShulkerBadgePlacement.load(
                TagValueInput.create(ProblemReporter.DISCARDING, registry, new CompoundTag())) == null,
                "Missing placement keys load as null");
        CompoundTag nonHorizontalTag = new CompoundTag();
        nonHorizontalTag.putString(ShulkerBadgePlacement.FACE_KEY, Direction.UP.getSerializedName());
        nonHorizontalTag.putString(ShulkerBadgePlacement.FACING_KEY, Direction.DOWN.getSerializedName());
        ShulkerBadgePlacement normalized = ShulkerBadgePlacement.load(
                TagValueInput.create(ProblemReporter.DISCARDING, registry, nonHorizontalTag));
        check(normalized != null && normalized.face() == Direction.UP && normalized.facing() == Direction.NORTH,
                "Non-horizontal stored facing falls back to NORTH");

        ItemStack source = BadgeExchange.plan(filled(Items.SHULKER_BOX), marker(), List.of(), -1).orElseThrow().target();
        var state = ((BlockItem) Items.SHULKER_BOX).getBlock().defaultBlockState();
        var serverEntity = new ShulkerBoxBlockEntity(BlockPos.ZERO, state);
        serverEntity.applyComponentsFromItemStack(source);

        CompoundTag updateTag = new CompoundTag();
        ShulkerBadgePlacement.writeUpdateTag(updateTag, serverEntity, original, registry);
        check(!updateTag.contains("Items"), "Update tag never leaks shulker contents under Items");
        CompoundTag horizontalUpdateTag = new CompoundTag();
        ShulkerBadgePlacement.writeUpdateTag(horizontalUpdateTag, serverEntity, horizontalA, registry);
        check(horizontalUpdateTag.contains(ShulkerBadgePlacement.FACE_KEY)
                        && !horizontalUpdateTag.contains(ShulkerBadgePlacement.FACING_KEY),
                "Horizontal face update tag omits facing key");
        CompoundTag components = updateTag.getCompound("components").orElseThrow();
        check(!components.contains("minecraft:container"), "Update tag omits container contents component");
        check(!components.contains("minecraft:custom_name"), "Update tag omits custom name component");

        var clientEntity = new ShulkerBoxBlockEntity(BlockPos.ZERO, state);
        clientEntity.loadWithComponents(TagValueInput.create(ProblemReporter.DISCARDING, registry, updateTag));
        same(clientEntity.components().get(BadgeData.COMPONENT).create(), marker(),
                "Client block entity restores synced badge component");
        check(original.equals(ShulkerBadgePlacement.load(
                TagValueInput.create(ProblemReporter.DISCARDING, registry, updateTag))),
                "Update tag carries badge placement");

        CompoundTag existingTag = new CompoundTag();
        CompoundTag existingComponents = new CompoundTag();
        existingComponents.putString("minecraft:custom_name", "\"Keep\"");
        existingTag.put("components", existingComponents);
        ShulkerBadgePlacement.writeUpdateTag(existingTag, serverEntity, original, registry);
        CompoundTag mergedComponents = existingTag.getCompound("components").orElseThrow();
        check(mergedComponents.contains("minecraft:custom_name") && mergedComponents.contains("bundle_badges:badge"),
                "Merging into existing components preserves existing entries");

        var emptyEntity = new ShulkerBoxBlockEntity(BlockPos.ZERO, state);
        CompoundTag emptyUpdateTag = new CompoundTag();
        ShulkerBadgePlacement.writeUpdateTag(emptyUpdateTag, emptyEntity, original, registry);
        check(emptyUpdateTag.isEmpty(), "Unbadged shulker produces an empty update tag");
        clientEntity.loadWithComponents(TagValueInput.create(ProblemReporter.DISCARDING, registry, emptyUpdateTag));
        check(!clientEntity.components().has(BadgeData.COMPONENT),
                "Loading an empty update tag clears any previously synced badge");
    }

    private static void worldExchanges() {
        ItemStack badge = marker();
        ItemStackTemplate badgeTemplate = ItemStackTemplate.fromNonEmptyStack(badge);

        // Set from single item (hand empties)
        ItemStack single = badge.copy();
        var setSingle = BadgeExchange.planForBlock(null, single, List.of(single.copy()), 0).orElseThrow();
        same(setSingle.badge().create(), badge, "Single-item world set stores badge metadata");
        check(setSingle.hand().isEmpty() && setSingle.inventory().getFirst().isEmpty(),
                "Single-item world set empties the main hand slot");

        // Set from stack (count decreases by 1)
        ItemStack emeralds = new ItemStack(Items.EMERALD, 5);
        var setStack = BadgeExchange.planForBlock(null, emeralds, List.of(emeralds.copy()), 0).orElseThrow();
        same(setStack.badge().create(), new ItemStack(Items.EMERALD), "Stack world set takes one item as badge");
        check(setStack.hand().getCount() == 4 && setStack.inventory().getFirst().getCount() == 4,
                "Stack world set decrements main hand count by one");

        // Retrieve with empty hand
        var retrieve = BadgeExchange.planForBlock(badgeTemplate, ItemStack.EMPTY, List.of(ItemStack.EMPTY), 0).orElseThrow();
        check(retrieve.badge() == null, "Empty-hand world interact clears the badge");
        same(retrieve.hand(), badge, "Empty-hand world interact returns the badge to main hand");
        same(retrieve.inventory().getFirst(), badge, "Empty-hand world interact writes returned badge to selected slot");

        // Retrieve from unbadged shulker
        var noop = BadgeExchange.planForBlock(null, ItemStack.EMPTY, List.of(ItemStack.EMPTY), 0).orElseThrow();
        check(noop.badge() == null && noop.hand().isEmpty(), "Empty-hand interact on unbadged shulker creates no item");

        // Swap with 1 item when inventory is completely full (succeeds in-place)
        ItemStack stone = new ItemStack(Items.STONE, 64);
        ItemStack oneEmerald = new ItemStack(Items.EMERALD);
        var swapSingleFull = BadgeExchange.planForBlock(badgeTemplate, oneEmerald, List.of(oneEmerald.copy(), stone), 0)
                .orElseThrow();
        same(swapSingleFull.badge().create(), oneEmerald, "Single-item swap sets new badge even when full");
        same(swapSingleFull.hand(), badge, "Single-item swap returns old badge to main hand");
        same(swapSingleFull.inventory().get(0), badge, "Single-item swap updates selected slot");
        same(swapSingleFull.inventory().get(1), stone, "Single-item swap leaves other slots untouched");

        // Swap with stack of different item when full (rejected) vs with free slot (returns old badge to inventory)
        List<ItemStack> fullInv = List.of(emeralds.copy(), stone.copy());
        check(BadgeExchange.planForBlock(badgeTemplate, emeralds, fullInv, 0).isEmpty(),
                "Stack swap with different item is rejected when inventory is full");
        same(fullInv.get(0), emeralds, "Rejected world swap preserves main hand");
        same(fullInv.get(1), stone, "Rejected world swap preserves other slots");

        var swapStackSpace = BadgeExchange.planForBlock(badgeTemplate, emeralds, List.of(emeralds.copy(), ItemStack.EMPTY), 0)
                .orElseThrow();
        same(swapStackSpace.badge().create(), new ItemStack(Items.EMERALD), "Stack swap sets new badge");
        check(swapStackSpace.hand().getCount() == 4 && swapStackSpace.inventory().get(0).getCount() == 4,
                "Stack swap decrements main hand count by one");
        same(swapStackSpace.inventory().get(1), badge, "Stack swap returns old badge to free inventory slot");

        // Swap with stack of identical item when full (net-0 count change, supports moving face when full)
        ItemStack badgeStack = new ItemStack(Items.EMERALD, 64);
        var sameStackTemplate = ItemStackTemplate.fromNonEmptyStack(new ItemStack(Items.EMERALD));
        var swapIdenticalFull = BadgeExchange.planForBlock(sameStackTemplate, badgeStack, List.of(badgeStack.copy(), stone), 0)
                .orElseThrow();
        same(swapIdenticalFull.badge().create(), new ItemStack(Items.EMERALD), "Identical stack swap keeps badge");
        check(swapIdenticalFull.hand().getCount() == 64 && swapIdenticalFull.inventory().get(0).getCount() == 64,
                "Identical stack swap succeeds with net-zero count change even at max stack size");

        // Same face with matching below-max stack retrieves into main hand
        ItemStack oneSame = new ItemStack(Items.EMERALD, 1);
        var retrieveOneSame = BadgeExchange.planForBlock(sameStackTemplate, oneSame,
                List.of(oneSame.copy(), stone), 0, true).orElseThrow();
        check(retrieveOneSame.badge() == null && retrieveOneSame.hand().getCount() == 2
                        && retrieveOneSame.inventory().get(0).getCount() == 2,
                "Same face with single matching stackable item retrieves into hand even when full");
        ItemStack almostFullSame = new ItemStack(Items.EMERALD, 63);
        var retrieveAlmostFullSame = BadgeExchange.planForBlock(sameStackTemplate, almostFullSame,
                List.of(almostFullSame.copy(), stone), 0, true).orElseThrow();
        check(retrieveAlmostFullSame.badge() == null && retrieveAlmostFullSame.hand().getCount() == 64
                        && retrieveAlmostFullSame.inventory().get(0).getCount() == 64,
                "Same face with 63 matching items retrieves to fill the stack");
        var keepFullSame = BadgeExchange.planForBlock(sameStackTemplate, badgeStack,
                List.of(badgeStack.copy(), stone), 0, true).orElseThrow();
        check(keepFullSame.badge() != null && keepFullSame.hand().getCount() == 64,
                "Same face with full stack does not retrieve");
        var keepUnstackableSame = BadgeExchange.planForBlock(badgeTemplate, badge,
                List.of(badge.copy(), stone), 0, true).orElseThrow();
        check(keepUnstackableSame.badge() != null && keepUnstackableSame.hand().getCount() == 1,
                "Same face with matching unstackable item does not retrieve");

        // Different face with matching below-max stack moves/re-orients instead of retrieving
        ItemStack twelveSame = new ItemStack(Items.EMERALD, 12);
        var moveSameFace = BadgeExchange.planForBlock(sameStackTemplate, twelveSame,
                List.of(twelveSame.copy(), stone), 0, false).orElseThrow();
        check(moveSameFace.badge() != null && moveSameFace.hand().getCount() == 12
                        && moveSameFace.inventory().get(0).getCount() == 12,
                "Different face with matching below-max stack keeps badge with net-zero count change");

        // World force retrieve ignores held item and puts badge into inventory
        ItemStack pickaxe = new ItemStack(Items.DIAMOND_PICKAXE);
        var blockForceEmpty = BadgeExchange.planBlockRetrieve(badgeTemplate,
                List.of(pickaxe.copy(), ItemStack.EMPTY), 0).orElseThrow();
        check(blockForceEmpty.badge() == null, "World force retrieve clears badge");
        same(blockForceEmpty.hand(), pickaxe, "World force retrieve leaves held tool untouched");
        same(blockForceEmpty.inventory().get(1), badge, "World force retrieve places badge in empty slot");

        var blockForceMerge = BadgeExchange.planBlockRetrieve(sameStackTemplate,
                List.of(pickaxe.copy(), new ItemStack(Items.EMERALD, 5)), 0).orElseThrow();
        check(blockForceMerge.inventory().get(1).getCount() == 6,
                "World force retrieve merges into matching inventory stack");

        var blockForceSelfMerge = BadgeExchange.planBlockRetrieve(sameStackTemplate,
                List.of(twelveSame.copy(), stone.copy()), 0).orElseThrow();
        check(blockForceSelfMerge.hand().getCount() == 13 && blockForceSelfMerge.inventory().get(0).getCount() == 13,
                "World force retrieve merges into non-full matching main hand when other slots are full");

        var blockForceEmptyHand = BadgeExchange.planBlockRetrieve(badgeTemplate,
                List.of(ItemStack.EMPTY, ItemStack.EMPTY), 0).orElseThrow();
        same(blockForceEmptyHand.hand(), badge, "World force retrieve with empty hand returns badge to slot 0");

        List<ItemStack> fullTools = List.of(pickaxe.copy(), stone.copy());
        check(BadgeExchange.planBlockRetrieve(badgeTemplate, fullTools, 0).isEmpty(),
                "World force retrieve rejects when inventory is completely full");
        same(fullTools.get(0), pickaxe, "Rejected world force retrieve preserves held item");
        same(fullTools.get(1), stone, "Rejected world force retrieve preserves inventory");

        var blockForceNoop = BadgeExchange.planBlockRetrieve(null, fullTools, 0).orElseThrow();
        check(blockForceNoop.badge() == null && ItemStack.matches(blockForceNoop.hand(), pickaxe),
                "World force retrieve on unbadged shulker is a no-op");

        // Reject invalid badge items
        check(BadgeExchange.planForBlock(null, filled(Items.SHULKER_BOX), List.of(ItemStack.EMPTY), 0).isEmpty(),
                "Filled shulker box cannot be set as world badge");
        ItemStack badgedTarget = BadgeExchange.plan(new ItemStack(Items.SHULKER_BOX), badge, List.of(), -1)
                .orElseThrow().target();
        check(BadgeExchange.planForBlock(null, badgedTarget, List.of(ItemStack.EMPTY), 0).isEmpty(),
                "Badged item cannot be set as world badge");

        // applyBadgeComponent preserves other components on set and remove
        var state = ((BlockItem) Items.SHULKER_BOX).getBlock().defaultBlockState();
        var shulker = new ShulkerBoxBlockEntity(BlockPos.ZERO, state);
        ItemStack named = filled(Items.SHULKER_BOX);
        CompoundTag customTag = new CompoundTag();
        customTag.putString("marker", "keep");
        named.set(DataComponents.CUSTOM_DATA, CustomData.of(customTag));
        shulker.applyComponentsFromItemStack(named);
        ShulkerBadgePlacement.applyBadgeComponent(shulker, badgeTemplate);
        same(shulker.components().get(BadgeData.COMPONENT).create(), badge,
                "applyBadgeComponent sets badge component on block entity");
        check(shulker.components().get(DataComponents.CUSTOM_DATA).equals(named.get(DataComponents.CUSTOM_DATA)),
                "applyBadgeComponent preserves existing custom data when setting badge");
        check(shulker.collectComponents().get(DataComponents.CUSTOM_NAME).equals(named.get(DataComponents.CUSTOM_NAME)),
                "applyBadgeComponent preserves existing custom name when setting badge");
        ShulkerBadgePlacement.applyBadgeComponent(shulker, null);
        check(!shulker.components().has(BadgeData.COMPONENT),
                "applyBadgeComponent removes badge component when null");
        check(shulker.components().get(DataComponents.CUSTOM_DATA).equals(named.get(DataComponents.CUSTOM_DATA)),
                "applyBadgeComponent preserves existing custom data when clearing badge");
        check(shulker.collectComponents().get(DataComponents.CUSTOM_NAME).equals(named.get(DataComponents.CUSTOM_NAME)),
                "applyBadgeComponent preserves existing custom name when clearing badge");
    }
}
