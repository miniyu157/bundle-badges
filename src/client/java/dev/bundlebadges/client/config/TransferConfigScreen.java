package dev.bundlebadges.client.config;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.CycleButton;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.layouts.LinearLayout;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.options.OptionsSubScreen;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;

final class TransferConfigScreen extends OptionsSubScreen {
    private CycleButton<Boolean> durability;
    private Button reset;

    TransferConfigScreen(Screen parent) {
        super(parent, Minecraft.getInstance().options, Component.translatable("bundle_badges.config.transfer_details"));
    }

    @Override
    protected void addOptions() {
        durability = CycleButton.onOffBuilder(ClientConfig.ignoreDurability())
                .withTooltip(value -> Tooltip.create(
                        Component.translatable("bundle_badges.config.ignore_durability.description")))
                .create(0, 0, 310, 20, Component.translatable("bundle_badges.config.ignore_durability"),
                        (button, enabled) -> setIgnoreDurability(enabled));
        list.addBig(durability);
    }

    @Override
    protected void addFooter() {
        LinearLayout footer = layout.addToFooter(LinearLayout.horizontal().spacing(8));
        reset = Button.builder(Component.translatable("bundle_badges.config.reset_defaults"), button -> {
            durability.setValue(true);
            setIgnoreDurability(true);
        }).width(150).build();
        reset.active = !ClientConfig.ignoreDurability();
        footer.addChild(reset);
        footer.addChild(Button.builder(CommonComponents.GUI_BACK, button -> onClose()).width(150).build());
    }

    private void setIgnoreDurability(boolean enabled) {
        ClientConfig.setIgnoreDurability(enabled);
        reset.active = !enabled;
    }

    @Override
    public void onClose() {
        minecraft.gui.setScreen(lastScreen);
    }
}
