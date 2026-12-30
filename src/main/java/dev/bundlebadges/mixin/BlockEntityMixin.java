package dev.bundlebadges.mixin;

import dev.bundlebadges.badge.BadgeTarget;
import dev.bundlebadges.badge.ShulkerBadgeAccess;
import dev.bundlebadges.badge.ShulkerBadgePlacement;
//? if >=26.4 {
import net.minecraft.core.HolderGetter;
//?} else {
/*import net.minecraft.core.HolderLookup;
*///?}
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.ShulkerBoxBlockEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(BlockEntity.class)
public abstract class BlockEntityMixin {
    @Inject(method = "getUpdateTag", at = @At("RETURN"))
    private void bundleBadges$appendShulkerBadgeUpdateTag(
            //? if >=26.4 {
            HolderGetter.Provider registries,
            //?} else {
            /*HolderLookup.Provider registries,
            *///?}
            CallbackInfoReturnable<CompoundTag> cir) {
        if ((Object) this instanceof ShulkerBoxBlockEntity shulker) {
            ShulkerBadgePlacement.writeUpdateTag(
                    cir.getReturnValue(),
                    shulker,
                    ((ShulkerBadgeAccess) shulker).bundleBadges$getBadgePlacement(),
                    registries);
        }
    }

    @Inject(method = "getUpdatePacket", at = @At("HEAD"), cancellable = true)
    private void bundleBadges$createShulkerBadgeUpdatePacket(
            CallbackInfoReturnable<Packet<ClientGamePacketListener>> cir) {
        if ((Object) this instanceof ShulkerBoxBlockEntity shulker
                && BadgeTarget.isVanillaShulkerBlock(shulker.getBlockState().getBlock())) {
            cir.setReturnValue(ClientboundBlockEntityDataPacket.create(shulker));
        }
    }
}
