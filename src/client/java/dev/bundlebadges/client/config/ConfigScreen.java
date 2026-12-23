package dev.bundlebadges.client.config;

import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.options.OptionsSubScreen;
import net.minecraft.network.chat.Component;

abstract class ConfigScreen extends OptionsSubScreen {
    private static final int MOD_MENU_FOOTER_HEIGHT = 36;
    private static final boolean BLUR_LOADED = FabricLoader.getInstance().isModLoaded("blur");

    ConfigScreen(Screen parent, Component title) {
        super(parent, Minecraft.getInstance().options, title);
        layout.setFooterHeight(MOD_MENU_FOOTER_HEIGHT);
    }

    @Override
    //? if >=26.4 {
    public void extractBackground(GuiGraphicsExtractor graphics) {
        if (!BLUR_LOADED) {
            super.extractBackground(graphics);
            return;
        }
        if (minecraft.level == null) {
            extractPanorama(graphics);
        }
    //? } else {
    /*public void extractBackground(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float delta) {
        if (!BLUR_LOADED) {
            super.extractBackground(graphics, mouseX, mouseY, delta);
            return;
        }
        if (minecraft.level == null) {
            extractPanorama(graphics, delta);
        }
    *///? }
        extractBlurredBackground(graphics);
        minecraft.gui.hud.extractDeferredSubtitles();
    }

    @Override
    public void onClose() {
        minecraft.gui.setScreen(lastScreen);
    }
}
