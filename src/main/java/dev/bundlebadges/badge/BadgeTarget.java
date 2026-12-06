package dev.bundlebadges.badge;

import java.util.Optional;
import net.minecraft.world.item.BundleItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;

public enum BadgeTarget {
    BUNDLE,
    SHULKER_BOX;

    public static Optional<BadgeTarget> of(ItemStack stack) {
        Item item = stack.getItem();
        if (item instanceof BundleItem) {
            return Optional.of(BUNDLE);
        }
        if (isVanillaShulkerItem(item)) {
            return Optional.of(SHULKER_BOX);
        }
        return Optional.empty();
    }

    public static boolean isVanillaShulkerBlock(Block block) {
        return block == Blocks.SHULKER_BOX || Blocks.DYED_SHULKER_BOX.asList().contains(block);
    }

    private static boolean isVanillaShulkerItem(Item item) {
        return item == Items.SHULKER_BOX || Items.DYED_SHULKER_BOX.asList().contains(item);
    }
}
