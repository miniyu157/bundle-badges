package dev.bundlebadges.client.mixin;

import dev.bundlebadges.client.preview.PreviewLayout;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.tooltip.ClientBundleTooltip;
import net.minecraft.client.gui.screens.inventory.tooltip.ClientTooltipComponent;
import net.minecraft.world.item.component.BundleContents;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ClientBundleTooltip.class)
public abstract class BundlePreviewMixin {
    @Shadow @Final private BundleContents contents;

    @Inject(method = "extractSelectedItemTooltip", at = @At("HEAD"), cancellable = true)
    private void bundleBadges$details(Font font, GuiGraphicsExtractor graphics, int x, int y, int width,
                                     CallbackInfo ci) {
        var selected = contents.getSelectedItem();
        if (selected == null) {
            return;
        }
        var stack = selected.create();
        var details = PreviewLayout.details(stack, font);
        if (details.isEmpty()) {
            return;
        }
        List<ClientTooltipComponent> components = new ArrayList<>(PreviewLayout.components(
                List.of(stack.getStyledHoverName()), font, graphics.guiWidth()));
        components.addAll(details);
        PreviewLayout.draw(font, graphics, stack, components, x, y, width);
        ci.cancel();
    }
}
