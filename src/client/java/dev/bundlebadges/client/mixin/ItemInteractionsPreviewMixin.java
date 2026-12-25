package dev.bundlebadges.client.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.sugar.Local;
import dev.bundlebadges.client.preview.PreviewLayout;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.tooltip.ClientTooltipComponent;
import net.minecraft.client.gui.screens.inventory.tooltip.ClientTooltipPositioner;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;

@Pseudo
@Mixin(targets = "fuzs.iteminteractions.common.api.v2.client.gui.screens.inventory.tooltip.ClientItemStorageTooltip", remap = false)
public interface ItemInteractionsPreviewMixin {
    @ModifyExpressionValue(method = "extractSelectedItemTooltip", at = @At(value = "INVOKE",
            target = "Lfuzs/iteminteractions/common/api/v2/client/gui/screens/inventory/tooltip/SelectedItemPreviewProvider;createSelectedItemComponents(Lfuzs/iteminteractions/common/api/v2/world/item/storage/ItemStorageHolder;Lnet/minecraft/world/item/ItemStack;)Ljava/util/List;"))
    default List<ClientTooltipComponent> bundleBadges$details(List<ClientTooltipComponent> original,
                                                             @Local ItemStack selected) {
        var details = PreviewLayout.storageDetails(this, selected, Minecraft.getInstance().font);
        if (details.isEmpty()) {
            return original;
        }
        List<ClientTooltipComponent> result = new ArrayList<>(original);
        result.addAll(Math.min(1, result.size()), details);
        return result;
    }

    @ModifyExpressionValue(method = "extractSelectedItemTooltip", at = @At(value = "FIELD",
            target = "Lnet/minecraft/client/gui/screens/inventory/tooltip/DefaultTooltipPositioner;INSTANCE:Lnet/minecraft/client/gui/screens/inventory/tooltip/ClientTooltipPositioner;"))
    default ClientTooltipPositioner bundleBadges$position(ClientTooltipPositioner original, @Local ItemStack selected) {
        return PreviewLayout.storageDetails(this, selected, Minecraft.getInstance().font).isEmpty()
                ? original : PreviewLayout.BOUNDED_POSITIONER;
    }
}
