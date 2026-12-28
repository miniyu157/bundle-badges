package dev.bundlebadges.client.config;

import dev.bundlebadges.BundleBadges;
import dev.bundlebadges.client.KeyBindings;
import dev.bundlebadges.client.platform.ClientPlatform;
import java.time.ZoneId;
import java.util.List;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.ChatFormatting;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.CycleButton;
import net.minecraft.client.gui.components.OptionsList;
import net.minecraft.client.gui.components.SpriteIconButton;
import net.minecraft.client.gui.components.StringWidget;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.layouts.LinearLayout;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.options.OptionsSubScreen;
import net.minecraft.client.gui.screens.options.controls.KeyBindsScreen;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.util.FormattedCharSequence;

public final class BadgeConfigScreen extends ConfigScreen {
    private static final Identifier MOD_ICON = BundleBadges.id("icon.png");
    private static final Identifier INFO_ICON = BundleBadges.id("info");
    private static final BuildInfo BUILD = BuildInfo.load();
    private StringWidget versionLabel;
    private List<FormattedCharSequence> versionTooltip;
    private CompactHeaderWidget badgesHeader;
    private List<FormattedCharSequence> badgesTooltip;
    private CompactHeaderWidget enhancementsHeader;
    private List<FormattedCharSequence> enhancementsTooltip;

    private TallOptionsList optionsList;
    private CycleButton<Boolean> badgeToggle;
    private CycleButton<Boolean> sortToggle;
    private CycleButton<Boolean> gatherToggle;
    private CycleButton<Boolean> detailsToggle;
    private CycleButton<Boolean> weightHintsToggle;
    private Button modifierKeyButton;
    private Button sortKeyButton;
    private Button gatherKeyButton;
    private Button resetButton;
    private GuideWidget guideWidget;

    public BadgeConfigScreen(Screen parent) {
        super(parent, Component.translatable("bundle_badges.config.title"));
    }

    @Override
    protected void addTitle() {
        super.addTitle();
        ZoneId zone = ZoneId.systemDefault();
        var label = BUILD.label(zone);
        versionLabel = addRenderableWidget(new StringWidget(label, font));
        // Keep explicit line breaks without wrapping the full commit hash at Tooltip's width limit.
        versionTooltip = font.split(BUILD.details(zone), Integer.MAX_VALUE);
    }

    @Override
    //? if >=26.4 {
    public void extractRenderState(GuiGraphicsExtractor graphics) {
        if (badgesHeader != null) {
            badgesHeader.resetRendered();
        }
        if (enhancementsHeader != null) {
            enhancementsHeader.resetRendered();
        }
        super.extractRenderState(graphics);
        int mouseX = graphics.mouseX();
        int mouseY = graphics.mouseY();
    //? } else {
    /*public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float delta) {
        if (badgesHeader != null) {
            badgesHeader.resetRendered();
        }
        if (enhancementsHeader != null) {
            enhancementsHeader.resetRendered();
        }
        super.extractRenderState(graphics, mouseX, mouseY, delta);
    *///? }
        if (versionLabel.isHovered()) {
            graphics.setTooltipForNextFrame(font, versionTooltip, mouseX, mouseY);
        } else if (optionsList.isMouseOver(mouseX, mouseY)) {
            if (badgesHeader != null && badgesTooltip != null && badgesHeader.isLabelHovered(mouseX, mouseY)) {
                graphics.setTooltipForNextFrame(font, badgesTooltip, mouseX, mouseY);
            } else if (enhancementsHeader != null && enhancementsTooltip != null
                    && enhancementsHeader.isLabelHovered(mouseX, mouseY)) {
                graphics.setTooltipForNextFrame(font, enhancementsTooltip, mouseX, mouseY);
            }
        }
    }

    @Override
    protected void addContents() {
        optionsList = layout.addToContents(new TallOptionsList(minecraft, width, this));
        list = optionsList;
        addOptions();
    }

    @Override
    protected void addOptions() {
        badgesHeader = new CompactHeaderWidget(310,
                Component.translatable("bundle_badges.config.section.badges"), font, INFO_ICON);
        optionsList.addCompactHeader(badgesHeader);

        Component badgesName = Component.translatable("bundle_badges.config.badges");
        badgeToggle = CycleButton.onOffBuilder(ClientConfig.badgesEnabled())
                .withTooltip(value -> Tooltip.create(
                        Component.translatable("bundle_badges.config.badges.description")))
                .create(0, 0, 150, 20, badgesName, (button, enabled) -> {
                    ClientConfig.setBadgesEnabled(enabled);
                    updateResetButton();
                });
        modifierKeyButton = Button.builder(modifierKeyLabel(), button ->
                        minecraft.gui.setScreen(new KeyBindsScreen(this, options)))
                .width(150)
                .tooltip(Tooltip.create(Component.translatable("bundle_badges.config.modifier_key.description")))
                .build();
        optionsList.addSmall(badgeToggle, modifierKeyButton);

        guideWidget = new GuideWidget(310, 36, font);
        optionsList.addGuide(guideWidget);

        enhancementsHeader = new CompactHeaderWidget(310,
                Component.translatable("bundle_badges.config.section.enhancements"), font, INFO_ICON);
        optionsList.addCompactHeader(enhancementsHeader);
        updateSectionTooltips();

        Component sortingName = Component.translatable("bundle_badges.config.bundle_sorting");
        sortToggle = CycleButton.onOffBuilder(ClientConfig.bundleSortingEnabled())
                .withTooltip(value -> Tooltip.create(
                        Component.translatable("bundle_badges.config.bundle_sorting.description")))
                .create(0, 0, 150, 20, sortingName, (button, enabled) -> {
                    ClientConfig.setBundleSortingEnabled(enabled);
                    updateResetButton();
                });
        sortKeyButton = Button.builder(sortKeyBindingLabel(), button ->
                        minecraft.gui.setScreen(new KeyBindsScreen(this, options)))
                .width(150)
                .tooltip(Tooltip.create(Component.translatable("bundle_badges.config.sort_key_binding.description")))
                .build();
        optionsList.addSmall(sortToggle, sortKeyButton);

        Component gatheringName = Component.translatable("bundle_badges.config.bundle_gathering");
        gatherToggle = CycleButton.onOffBuilder(ClientConfig.bundleGatheringEnabled())
                .withTooltip(value -> Tooltip.create(
                        Component.translatable("bundle_badges.config.bundle_gathering.description")))
                .create(0, 0, 126, 20, gatheringName, (button, enabled) -> {
                    ClientConfig.setBundleGatheringEnabled(enabled);
                    updateResetButton();
                });
        gatherKeyButton = Button.builder(gatherKeyBindingLabel(), button ->
                        minecraft.gui.setScreen(new KeyBindsScreen(this, options)))
                .width(150)
                .tooltip(Tooltip.create(Component.translatable("bundle_badges.config.gather_key_binding.description")))
                .build();
        Component title = Component.translatable("bundle_badges.config.transfer_details");
        var settings = SpriteIconButton.builder(title, button ->
                        minecraft.gui.setScreen(new TransferConfigScreen(this)), true)
                .size(20, 20).sprite(BundleBadges.id("settings"), 15, 15).tooltip(title).build();
        optionsList.addTransferRow(gatherToggle, gatherKeyButton, settings);

        Component detailsName = Component.translatable("bundle_badges.config.selected_item_details");
        detailsToggle = CycleButton.onOffBuilder(ClientConfig.selectedItemDetailsEnabled())
                .withTooltip(value -> Tooltip.create(
                        Component.translatable("bundle_badges.config.selected_item_details.description")))
                .create(0, 0, 310, 20, detailsName, (button, enabled) -> {
                    ClientConfig.setSelectedItemDetailsEnabled(enabled);
                    updateResetButton();
                });
        optionsList.addBig(detailsToggle);

        Component weightHintsName = Component.translatable("bundle_badges.config.bundle_weight_hints");
        weightHintsToggle = CycleButton.onOffBuilder(ClientConfig.bundleWeightHintsEnabled())
                .withTooltip(value -> Tooltip.create(
                        Component.translatable("bundle_badges.config.bundle_weight_hints.description")))
                .create(0, 0, 310, 20, weightHintsName, (button, enabled) -> {
                    ClientConfig.setBundleWeightHintsEnabled(enabled);
                    updateResetButton();
                });
        optionsList.addBig(weightHintsToggle);
    }

    @Override
    protected void addFooter() {
        LinearLayout footer = layout.addToFooter(LinearLayout.horizontal().spacing(8));
        resetButton = Button.builder(Component.translatable("bundle_badges.config.reset_defaults"), button -> resetDefaults())
                .width(150)
                .tooltip(Tooltip.create(Component.translatable("bundle_badges.config.reset_defaults.description")))
                .build();
        footer.addChild(resetButton);
        footer.addChild(Button.builder(CommonComponents.GUI_DONE, button -> onClose()).width(150).build());
        updateResetButton();
    }

    @Override
    protected void repositionElements() {
        super.repositionElements();
        int left = width - versionLabel.getWidth() - 6;
        int middle = layout.getHeaderHeight() / 2;
        boolean fits = left >= (width + font.width(title)) / 2 + 6;
        versionLabel.setPosition(left, fits ? middle - font.lineHeight / 2 : middle + font.lineHeight / 2 + 2);
        updateResetButton();
        if (modifierKeyButton != null) {
            modifierKeyButton.setMessage(modifierKeyLabel());
        }
        if (sortKeyButton != null) {
            sortKeyButton.setMessage(sortKeyBindingLabel());
        }
        if (gatherKeyButton != null) {
            gatherKeyButton.setMessage(gatherKeyBindingLabel());
        }
        if (guideWidget != null) {
            guideWidget.setMessage(guideMessage());
        }
        updateSectionTooltips();
    }

    private void updateSectionTooltips() {
        int maxWidth = Math.min(220, Math.max(140, width - 24));
        badgesTooltip = font.split(badgesTooltipComponent(), maxWidth);
        enhancementsTooltip = font.split(enhancementsTooltipComponent(), maxWidth);
    }

    private static Component badgesTooltipComponent() {
        return Component.translatable("bundle_badges.config.section.enhancements.tooltip.title")
                .withStyle(ChatFormatting.WHITE)
                .append("\n\n")
                .append(modCompatibilityEntry("Metal Bundles", "metalbundles",
                        "bundle_badges.config.section.badges.tooltip.metal_bundles"));
    }

    private static Component enhancementsTooltipComponent() {
        var text = Component.translatable("bundle_badges.config.section.enhancements.tooltip.title")
                .withStyle(ChatFormatting.WHITE);
        text.append("\n\n").append(modCompatibilityEntry("Metal Bundles", "metalbundles",
                "bundle_badges.config.section.enhancements.tooltip.metal_bundles"));
        text.append("\n\n").append(modCompatibilityEntry("Easy Shulker Boxes", "easyshulkerboxes",
                "bundle_badges.config.section.enhancements.tooltip.easy_shulker_boxes"));
        return text;
    }

    private static Component modCompatibilityEntry(String name, String modId, String descriptionKey) {
        boolean loaded = FabricLoader.getInstance().isModLoaded(modId);
        Component status = Component.translatable(loaded
                        ? "bundle_badges.config.section.enhancements.tooltip.installed"
                        : "bundle_badges.config.section.enhancements.tooltip.not_installed")
                .withStyle(loaded ? ChatFormatting.GREEN : ChatFormatting.GRAY);
        return Component.literal(name).withStyle(ChatFormatting.AQUA)
                .append(Component.literal(" (").withStyle(ChatFormatting.GRAY))
                .append(status)
                .append(Component.literal(")").withStyle(ChatFormatting.GRAY))
                .append("\n")
                .append(Component.translatable(descriptionKey).withStyle(ChatFormatting.GRAY));
    }

    private static Component modifierKeyLabel() {
        return CommonComponents.optionNameValue(
                Component.translatable("bundle_badges.config.modifier_key"), boundKeyName(KeyBindings.EDIT_BADGE));
    }

    private static Component sortKeyBindingLabel() {
        return CommonComponents.optionNameValue(
                Component.translatable("bundle_badges.config.sort_key_binding"), boundKeyName(KeyBindings.SORT_BUNDLE));
    }

    private static Component gatherKeyBindingLabel() {
        return CommonComponents.optionNameValue(
                Component.translatable("bundle_badges.config.gather_key_binding"), boundKeyName(KeyBindings.GATHER_BUNDLE));
    }

    private static Component guideMessage() {
        return Component.translatable("bundle_badges.config.guide", boundKeyName(KeyBindings.EDIT_BADGE));
    }

    private static Component boundKeyName(KeyMapping mapping) {
        return mapping.getTranslatedKeyMessage().copy().withStyle(ChatFormatting.AQUA);
    }

    private void resetDefaults() {
        ClientConfig.setBadgesEnabled(true);
        ClientConfig.setBundleSortingEnabled(true);
        ClientConfig.setBundleGatheringEnabled(true);
        ClientConfig.setIgnoreDurability(true);
        ClientConfig.setSelectedItemDetailsEnabled(true);
        ClientConfig.setBundleWeightHintsEnabled(true);
        badgeToggle.setValue(true);
        sortToggle.setValue(true);
        gatherToggle.setValue(true);
        detailsToggle.setValue(true);
        weightHintsToggle.setValue(true);
        updateResetButton();
    }

    private void updateResetButton() {
        if (resetButton != null) {
            resetButton.active = !ClientConfig.badgesEnabled() || !ClientConfig.bundleSortingEnabled()
                    || !ClientConfig.bundleGatheringEnabled() || !ClientConfig.selectedItemDetailsEnabled()
                    || !ClientConfig.bundleWeightHintsEnabled() || !ClientConfig.ignoreDurability();
        }
    }

    private static final class TallOptionsList extends OptionsList {
        private final OptionsSubScreen owner;

        private TallOptionsList(Minecraft minecraft, int width, OptionsSubScreen owner) {
            super(minecraft, width, owner);
            this.owner = owner;
        }

        private void addTransferRow(AbstractWidget toggle, AbstractWidget key, AbstractWidget settings) {
            List<AbstractWidget> widgets = List.of(settings, toggle, key);
            addEntry(new AbstractEntry() {
                @Override
                public List<AbstractWidget> children() {
                    return widgets;
                }

                @Override
                public List<AbstractWidget> narratables() {
                    return widgets;
                }

                @Override
                //? if >=26.4 {
                public void extractContent(GuiGraphicsExtractor graphics, boolean hovered) {
                    positionWidgets(getContentY());
                    widgets.forEach(widget -> widget.extractRenderState(graphics));
                //? } else {
                /*public void extractContent(GuiGraphicsExtractor graphics, int mouseX, int mouseY, boolean hovered, float delta) {
                    positionWidgets(getContentY());
                    widgets.forEach(widget -> widget.extractRenderState(graphics, mouseX, mouseY, delta));
                *///? }
                }

                private void positionWidgets(int y) {
                    int center = owner.width / 2;
                    settings.setPosition(center - 155, y);
                    toggle.setPosition(center - 131, y);
                    key.setPosition(center + 5, y);
                }
            });
        }

        private void addCompactHeader(AbstractWidget widget) {
            addEntry(OptionsList.Entry.big(widget, owner), 18);
        }

        private void addGuide(AbstractWidget widget) {
            addEntry(OptionsList.Entry.big(widget, owner), 36);
        }
    }

    private static final class CompactHeaderWidget extends ClientPlatform.Widget {
        private static final int ICON_GAP = 4;
        private static final int ICON_SIZE = 9;

        private final Font font;
        private final Identifier infoSprite;
        private boolean rendered;

        private CompactHeaderWidget(int width, Component message, Font font, Identifier infoSprite) {
            super(0, 0, width, 18, message);
            this.font = font;
            this.infoSprite = infoSprite;
            this.active = false;
        }

        private void resetRendered() {
            rendered = false;
        }

        private boolean isLabelHovered(int mouseX, int mouseY) {
            if (!rendered || infoSprite == null) {
                return false;
            }
            int textWidth = font.width(getMessage());
            int left = getX() + (getWidth() - textWidth) / 2 - 2;
            int right = left + 2 + textWidth + ICON_GAP + ICON_SIZE + 2;
            return mouseX >= left && mouseX < right && mouseY >= getY() && mouseY < getY() + getHeight();
        }

        @Override
        protected void draw(GuiGraphicsExtractor graphics) {
            rendered = true;
            int textWidth = font.width(getMessage());
            int x = getX() + (getWidth() - textWidth) / 2;
            int y = getY() + 4;
            graphics.text(font, getMessage(), x, y, 0xFFAAAAAA, false);
            if (infoSprite != null) {
                ClientPlatform.drawSprite(graphics, infoSprite, x + textWidth + ICON_GAP, y, ICON_SIZE, ICON_SIZE);
            }
        }

        @Override
        protected void updateWidgetNarration(NarrationElementOutput narration) {
            defaultButtonNarrationText(narration);
        }
    }

    private static final class GuideWidget extends ClientPlatform.Widget {
        private final Font font;

        private GuideWidget(int width, int height, Font font) {
            super(0, 0, width, height, Component.empty());
            this.font = font;
            this.active = false;
        }

        @Override
        protected void draw(GuiGraphicsExtractor graphics) {
            int iconX = getX() + 4;
            int iconY = getY() + (getHeight() - 32) / 2;
            ClientPlatform.drawIcon(graphics, MOD_ICON, iconX, iconY, 32);
            int textX = iconX + 40;
            int textWidth = Math.max(1, getX() + getWidth() - textX);
            int lineHeight = font.lineHeight;
            var lines = font.split(getMessage(), textWidth);
            int textY = getY() + Math.max(0, (getHeight() - lines.size() * lineHeight) / 2);
            for (var line : lines) {
                graphics.text(font, line, textX, textY, 0xFFFFFFFF, false);
                textY += lineHeight;
            }
        }

        @Override
        protected void updateWidgetNarration(NarrationElementOutput narration) {
            defaultButtonNarrationText(narration);
        }
    }
}
