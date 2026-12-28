package dev.bundlebadges.client;

import dev.bundlebadges.client.platform.ClientPlatform;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

public final class ScreenErrorMessage {
    static final long DURATION_NANOS = 3_000_000_000L;

    private static Screen owner;
    private static Component message;
    private static long expiresAt;

    private ScreenErrorMessage() {
    }

    public static void initialize() {
        ScreenEvents.AFTER_INIT.register((client, screen, width, height) -> {
            ClientPlatform.afterExtract(screen, ScreenErrorMessage::draw);
            ScreenEvents.remove(screen).register(current -> {
                if (owner == current) {
                    owner = null;
                    message = null;
                }
            });
        });
    }

    public static void show(Component text) {
        owner = Minecraft.getInstance().gui.screen();
        message = text;
        expiresAt = System.nanoTime() + DURATION_NANOS;
    }

    public static void clear() {
        owner = null;
        message = null;
    }

    private static void draw(Screen screen, GuiGraphicsExtractor graphics) {
        if (owner != screen || message == null) {
            return;
        }
        if (System.nanoTime() >= expiresAt) {
            owner = null;
            message = null;
            return;
        }
        var font = screen.getFont();
        var lines = font.split(message, Math.max(1, Math.min(360, graphics.guiWidth() - 32)));
        int width = lines.stream().mapToInt(font::width).max().orElse(0);
        int height = lines.size() * font.lineHeight;
        int left = (graphics.guiWidth() - width) / 2;
        int top = Math.max(8, graphics.guiHeight() - height - 24);
        graphics.nextStratum();
        graphics.fill(left - 6, top - 5, left + width + 6, top + height + 5, 0xE0202020);
        for (int index = 0; index < lines.size(); index++) {
            var line = lines.get(index);
            graphics.text(font, line, (graphics.guiWidth() - font.width(line)) / 2,
                    top + index * font.lineHeight, 0xFFFFFFFF, true);
        }
    }
}
