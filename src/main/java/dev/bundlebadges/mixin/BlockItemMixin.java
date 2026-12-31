package dev.bundlebadges.mixin;

import dev.bundlebadges.badge.BadgeData;
import dev.bundlebadges.badge.BadgeTarget;
import dev.bundlebadges.badge.ShulkerBadgeAccess;
import dev.bundlebadges.badge.ShulkerBadgePlacement;
import dev.bundlebadges.network.WorldBadgeNetworking;
import net.minecraft.core.BlockPos;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.ShulkerBoxBlock;
import net.minecraft.world.level.block.entity.ShulkerBoxBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(BlockItem.class)
public abstract class BlockItemMixin {
    @Inject(method = "placeBlock", at = @At("RETURN"))
    private void bundleBadges$recordShulkerBadgePlacement(BlockPlaceContext context, BlockState state,
                                                          CallbackInfoReturnable<Boolean> cir) {
        if (!cir.getReturnValue() || !BadgeTarget.isVanillaShulkerBlock(state.getBlock())) {
            return;
        }
        if (context.getPlayer() == null || !context.getItemInHand().has(BadgeData.COMPONENT)) {
            return;
        }
        if (context.getLevel().getBlockEntity(context.getClickedPos()) instanceof ShulkerBoxBlockEntity shulker) {
            ShulkerBadgePlacement placement = WorldBadgeNetworking.prefersLidPlacement(context.getPlayer())
                    ? ShulkerBadgePlacement.onLid(
                            state.getValue(ShulkerBoxBlock.FACING),
                            context.getHorizontalDirection())
                    : ShulkerBadgePlacement.resolve(
                            state.getValue(ShulkerBoxBlock.FACING),
                            context.getNearestLookingDirection(),
                            context.getHorizontalDirection());
            ((ShulkerBadgeAccess) shulker).bundleBadges$setBadgePlacement(placement);
        }
    }

    @Inject(method = "updateBlockEntityComponents", at = @At("TAIL"))
    private static void bundleBadges$syncPlacedShulkerBadge(Level level, BlockPos pos, ItemStack stack,
                                                            CallbackInfo ci) {
        if (!level.isClientSide() && stack.has(BadgeData.COMPONENT)
                && level.getBlockEntity(pos) instanceof ShulkerBoxBlockEntity shulker
                && BadgeTarget.isVanillaShulkerBlock(shulker.getBlockState().getBlock())) {
            BlockState state = shulker.getBlockState();
            level.sendBlockUpdated(pos, state, state, Block.UPDATE_CLIENTS);
        }
    }
}
