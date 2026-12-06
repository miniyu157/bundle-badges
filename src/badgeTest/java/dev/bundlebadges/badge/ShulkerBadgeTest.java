package dev.bundlebadges.badge;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ItemStackTemplate;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.ItemContainerContents;
import net.minecraft.world.item.crafting.TransmuteRecipe;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.ShulkerBoxBlockEntity;

final class ShulkerBadgeTest {
    private static int assertions;

    static void run() {
        List<Item> items = new ArrayList<>();
        items.add(Items.SHULKER_BOX);
        items.addAll(Items.DYED_SHULKER_BOX.asList());
        for (Item item : items) {
            exchanges(item);
            persistence(item);
        }
        dropBoundaries();
        System.out.println("Shulker badge tests passed: " + assertions + " assertions");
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

    private static void same(ItemStack actual, ItemStack expected, String message) {
        check(ItemStack.matches(actual, expected), message);
    }

    private static void check(boolean value, String message) {
        assertions++;
        if (!value) {
            throw new AssertionError(message);
        }
    }
}
