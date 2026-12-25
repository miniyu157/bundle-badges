package dev.bundlebadges.client.preview;

import dev.bundlebadges.client.config.ClientConfig;
import dev.bundlebadges.client.mixin.BundleTooltipAccess;
import dev.bundlebadges.client.platform.ClientPlatform;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.tooltip.ClientBundleTooltip;
import net.minecraft.client.gui.screens.inventory.tooltip.ClientTooltipComponent;
import net.minecraft.client.gui.screens.inventory.tooltip.ClientTooltipPositioner;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import org.apache.commons.lang3.math.Fraction;
import org.joml.Vector2i;

public final class PreviewLayout {
    public static final ClientTooltipPositioner BOUNDED_POSITIONER = (screenWidth, screenHeight, x, y, width, height) ->
            new Vector2i(Math.max(8, Math.min(x, screenWidth - width - 8)),
                    Math.max(8, Math.min(y, screenHeight - height - 8)));

    private PreviewLayout() {
    }

    /** Lines shown under the name of the selected item {@code stack} in a bundle holding {@code capacity}. */
    public static List<ClientTooltipComponent> details(ItemStack stack, Fraction capacity, Font font) {
        Minecraft client = Minecraft.getInstance();
        List<Component> lines = detailLines(stack, capacity, Item.TooltipContext.of(client.level),
                ClientConfig.bundleWeightHintsEnabled(), ClientConfig.selectedItemDetailsEnabled());
        return components(lines, font, client.getWindow().getGuiScaledWidth());
    }

    /**
     * Lines shown under the name of the selected item in an Item Interactions storage tooltip. Only bundles have a
     * weight capacity and therefore weight hints.
     */
    public static List<ClientTooltipComponent> storageDetails(Object tooltip, ItemStack stack, Font font) {
        Fraction capacity = tooltip instanceof ClientBundleTooltip bundle ? capacity(bundle) : null;
        return details(stack, capacity, font);
    }

    static List<Component> detailLines(ItemStack stack, Fraction capacity, Item.TooltipContext context,
                                       boolean weightHints, boolean itemDetails) {
        List<Component> lines = new ArrayList<>();
        if (capacity != null && weightHints) {
            BundleWeightHints.line(stack, capacity).ifPresent(lines::add);
        }
        if (itemDetails) {
            lines.addAll(SelectedItemDetails.lines(stack, context));
        }
        return List.copyOf(lines);
    }

    /**
     * The weight the previewed bundle can hold. Item Interactions, through which Metal Bundles raises capacity, keeps
     * only how full the bundle is, so its capacity is derived from that.
     */
    public static Fraction capacity(ClientBundleTooltip tooltip) {
        if (tooltip instanceof BundleFillRatio filled) {
            Fraction ratio = filled.bundleBadges$fillRatio();
            Fraction used = ((BundleTooltipAccess) tooltip).bundleBadges$contents().weight().result().orElse(null);
            if (used != null && ratio.compareTo(Fraction.ZERO) > 0) {
                return used.divideBy(ratio);
            }
        }
        return Fraction.ONE;
    }

    public static List<ClientTooltipComponent> components(List<Component> lines, Font font, int screenWidth) {
        List<ClientTooltipComponent> result = new ArrayList<>();
        int width = Math.max(1, Math.min(300, screenWidth - 24));
        for (Component line : lines) {
            font.split(line, width).forEach(text -> result.add(ClientTooltipComponent.create(text)));
        }
        return result;
    }

    public static void draw(Font font, GuiGraphicsExtractor graphics, ItemStack stack,
                            List<ClientTooltipComponent> components, int x, int y, int width) {
        int maxWidth = components.stream().mapToInt(component -> component.getWidth(font)).max().orElse(0);
        int height = components.stream().mapToInt(component -> component.getHeight(font)).sum() + 2;
        ClientPlatform.drawTooltip(graphics, font, components, x + width / 2 - maxWidth / 2, y - height - 8,
                BOUNDED_POSITIONER, stack.get(DataComponents.TOOLTIP_STYLE));
    }
}
