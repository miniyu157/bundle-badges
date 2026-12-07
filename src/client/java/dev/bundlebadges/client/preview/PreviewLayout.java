package dev.bundlebadges.client.preview;

import dev.bundlebadges.client.config.ClientConfig;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.tooltip.ClientTooltipComponent;
import net.minecraft.client.gui.screens.inventory.tooltip.ClientTooltipPositioner;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import org.joml.Vector2i;

public final class PreviewLayout {
    public static final ClientTooltipPositioner BOUNDED_POSITIONER = (screenWidth, screenHeight, x, y, width, height) ->
            new Vector2i(Math.max(8, Math.min(x, screenWidth - width - 8)),
                    Math.max(8, Math.min(y, screenHeight - height - 8)));

    private PreviewLayout() {
    }

    public static List<ClientTooltipComponent> details(ItemStack stack, Font font) {
        if (!ClientConfig.selectedItemDetailsEnabled()) {
            return List.of();
        }
        Minecraft client = Minecraft.getInstance();
        var lines = SelectedItemDetails.lines(stack, Item.TooltipContext.of(client.level));
        return components(lines, font, client.getWindow().getGuiScaledWidth());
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
        graphics.tooltip(font, components, x + width / 2 - maxWidth / 2, y - height - 8,
                BOUNDED_POSITIONER, stack.get(DataComponents.TOOLTIP_STYLE), false);
    }
}
