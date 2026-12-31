package dev.bundlebadges.client.config;

import dev.bundlebadges.client.WorldBadgeInput;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.CycleButton;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.layouts.LinearLayout;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;

final class WorldShulkerConfigScreen extends ConfigScreen {
    private CycleButton<Boolean> placeOnLid;
    private Button reset;

    WorldShulkerConfigScreen(Screen parent) {
        super(parent, Component.translatable("bundle_badges.config.world_shulker_details"));
    }

    @Override
    protected void addOptions() {
        placeOnLid = CycleButton.onOffBuilder(ClientConfig.shulkerBadgeOnLid())
                .withTooltip(value -> Tooltip.create(
                        Component.translatable("bundle_badges.config.shulker_badge_on_lid.description")))
                .create(0, 0, 310, 20, Component.translatable("bundle_badges.config.shulker_badge_on_lid"),
                        (button, enabled) -> setPlaceOnLid(enabled));
        list.addBig(placeOnLid);
    }

    @Override
    protected void addFooter() {
        LinearLayout footer = layout.addToFooter(LinearLayout.horizontal().spacing(8));
        reset = Button.builder(Component.translatable("bundle_badges.config.reset_defaults"), button -> {
            placeOnLid.setValue(false);
            setPlaceOnLid(false);
        }).width(150).build();
        reset.active = ClientConfig.shulkerBadgeOnLid();
        footer.addChild(reset);
        footer.addChild(Button.builder(CommonComponents.GUI_BACK, button -> onClose()).width(150).build());
    }

    private void setPlaceOnLid(boolean enabled) {
        ClientConfig.setShulkerBadgeOnLid(enabled);
        WorldBadgeInput.syncPlacementPreference();
        reset.active = enabled;
    }
}
