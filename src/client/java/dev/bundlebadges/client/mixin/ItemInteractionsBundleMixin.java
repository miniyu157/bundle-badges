package dev.bundlebadges.client.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.bundlebadges.client.preview.BundleFillRatio;
import dev.bundlebadges.client.preview.BundleWeightHints;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.world.item.ItemStack;
import org.apache.commons.lang3.math.Fraction;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;

@Pseudo
@Mixin(targets = "fuzs.iteminteractions.common.api.v2.client.gui.screens.inventory.tooltip.ClientBundleContentsTooltip", remap = false)
public abstract class ItemInteractionsBundleMixin implements BundleFillRatio {
    @Shadow @Final private Fraction weight;

    @Override
    public Fraction bundleBadges$fillRatio() {
        return weight;
    }

    //? if >=26.3 {
    @WrapOperation(method = "extractSlot", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/gui/GuiGraphicsExtractor;item(Lnet/minecraft/world/item/ItemStack;III)V"))
    private void bundleBadges$weightHint(GuiGraphicsExtractor graphics, ItemStack stack, int x, int y, int seed,
                                         Operation<Void> original) {
        BundleWeightHints.tintSlot(graphics, stack, x, y);
        original.call(graphics, stack, x, y, seed);
    }
    //? }
}
