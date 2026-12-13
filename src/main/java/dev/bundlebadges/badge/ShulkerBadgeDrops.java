package dev.bundlebadges.badge;

import java.util.List;
import net.fabricmc.fabric.api.loot.v3.LootTableEvents;
import net.minecraft.core.Holder;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.ShulkerBoxBlockEntity;
import net.minecraft.world.level.storage.loot.LootContext;
import net.minecraft.world.level.storage.loot.LootTable;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;

public final class ShulkerBadgeDrops {
    private ShulkerBadgeDrops() {
    }

    public static void initialize() {
        LootTableEvents.MODIFY_DROPS.register(ShulkerBadgeDrops::modifyDrops);
    }

    static void copyBadge(BlockEntity blockEntity, List<ItemStack> drops) {
        if (!(blockEntity instanceof ShulkerBoxBlockEntity)
                || !BadgeTarget.isVanillaShulkerBlock(blockEntity.getBlockState().getBlock())) {
            return;
        }
        var badge = blockEntity.components().get(BadgeData.COMPONENT);
        if (badge == null) {
            return;
        }
        var item = blockEntity.getBlockState().getBlock().asItem();
        for (ItemStack drop : drops) {
            if (drop.is(item)) {
                if (drop.getCount() == 1 && !drop.has(BadgeData.COMPONENT)) {
                    drop.set(BadgeData.COMPONENT, badge);
                }
                return;
            }
        }
    }

    private static void modifyDrops(Holder<LootTable> holder, LootContext context, List<ItemStack> drops) {
        //? if >=26.3 {
        var state = context.getOptional(LootContextParams.BLOCK_STATE);
        var blockEntity = context.getOptional(LootContextParams.BLOCK_ENTITY);
        //?} else {
        /*var state = context.getOptionalParameter(LootContextParams.BLOCK_STATE);
        var blockEntity = context.getOptionalParameter(LootContextParams.BLOCK_ENTITY);
        *///?}
        if (state == null || blockEntity == null || !state.equals(blockEntity.getBlockState())) {
            return;
        }
        var blockLootTable = state.getBlock().getLootTable();
        if (blockLootTable.isPresent() && holder.is(blockLootTable.get())) {
            copyBadge(blockEntity, drops);
        }
    }
}
