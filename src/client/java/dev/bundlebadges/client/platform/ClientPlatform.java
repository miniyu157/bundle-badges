package dev.bundlebadges.client.platform;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.bundlebadges.client.mixin.ContainerScreenAccess;
import java.util.List;
import java.util.function.BiConsumer;
import org.joml.Quaternionfc;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.inventory.tooltip.ClientTooltipComponent;
import net.minecraft.client.gui.screens.inventory.tooltip.ClientTooltipPositioner;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.inventory.Slot;
//? if >=26.4 {
import net.minecraft.client.gui.GuiPipeline;
//? } else {
/*import net.minecraft.client.renderer.RenderPipelines;
*///? }

/** Only the client API calls that differ between supported Minecraft versions. */
public final class ClientPlatform {
    private ClientPlatform() {
    }

    public static Slot hoveredSlot(Minecraft client, AbstractContainerScreen<?> screen) {
        //? if >=26.4 {
        var widget = ((ContainerScreenAccess) screen).bundleBadges$getSlot();
        return widget == null ? null : widget.slot();
        //? } else {
        /*return ((ContainerScreenAccess) screen).bundleBadges$getSlot(
                client.mouseHandler.getScaledXPos(client.getWindow()),
                client.mouseHandler.getScaledYPos(client.getWindow()));
        *///? }
    }

    public static void afterExtract(Screen screen, BiConsumer<Screen, GuiGraphicsExtractor> callback) {
        //? if >=26.4 {
        ScreenEvents.afterExtract(screen).register(callback::accept);
        //? } else {
        /*ScreenEvents.afterExtract(screen).register(
                (current, graphics, mouseX, mouseY, delta) -> callback.accept(current, graphics));
        *///? }
    }

    public static void drawIcon(GuiGraphicsExtractor graphics, Identifier icon, int x, int y, int size) {
        //? if >=26.4 {
        graphics.blit(GuiPipeline.TEXTURED, icon, x, y, 0.0f, 0.0f, size, size, size, size);
        //? } else {
        /*graphics.blit(RenderPipelines.GUI_TEXTURED, icon, x, y, 0.0f, 0.0f, size, size, size, size);
        *///? }
    }

    public static void drawSprite(GuiGraphicsExtractor graphics, Identifier sprite, int x, int y, int width, int height) {
        //? if >=26.4 {
        graphics.blitSprite(GuiPipeline.TEXTURED, sprite, x, y, width, height);
        //? } else {
        /*graphics.blitSprite(RenderPipelines.GUI_TEXTURED, sprite, x, y, width, height);
        *///? }
    }

    public static void drawTooltip(GuiGraphicsExtractor graphics, Font font,
                                   List<ClientTooltipComponent> components, int x, int y,
                                   ClientTooltipPositioner positioner, Identifier style) {
        //? if >=26.4 {
        graphics.tooltip(font, components, x, y, positioner, style, 0);
        //? } elif >=26.3 {
        /*graphics.tooltip(font, components, x, y, positioner, style, false);
        *///? } else {
        /*graphics.tooltip(font, components, x, y, positioner, style);
        *///? }
    }

    public static void rotate(PoseStack poseStack, Quaternionfc rotation) {
        //? if >=26.3 {
        poseStack.rotate(rotation);
        //? } else {
        /*poseStack.mulPose(rotation);
        *///? }
    }

    public abstract static class Widget extends AbstractWidget {
        protected Widget(int x, int y, int width, int height, Component message) {
            super(x, y, width, height, message);
        }

        @Override
        //? if >=26.4 {
        protected final void extractWidgetRenderState(GuiGraphicsExtractor graphics) {
        //? } else {
        /*protected final void extractWidgetRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
        *///? }
            draw(graphics);
        }

        protected abstract void draw(GuiGraphicsExtractor graphics);
    }
}
