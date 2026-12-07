package dev.bundlebadges.badge;

import net.minecraft.world.item.BundleItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;

public final class BadgeTarget {
    private BadgeTarget() {
    }

    public static boolean is(ItemStack stack) {
        Item item = stack.getItem();
        return item instanceof BundleItem || isVanillaShulkerItem(item);
    }

    public static boolean isVanillaShulkerBlock(Block block) {
        return block == Blocks.SHULKER_BOX || Blocks.DYED_SHULKER_BOX.asList().contains(block);
    }

    private static boolean isVanillaShulkerItem(Item item) {
        return item == Items.SHULKER_BOX || Items.DYED_SHULKER_BOX.asList().contains(item);
    }
}
