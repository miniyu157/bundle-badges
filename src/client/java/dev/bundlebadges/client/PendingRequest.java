package dev.bundlebadges.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

/**
 * The single request a feature may have in flight, bound to the screen it was sent from.
 * Request ids increase within one connection because the server rejects ids it has already seen.
 */
final class PendingRequest {
    private static final long TIMEOUT_NANOS = 10_000_000_000L;

    private Screen screen;
    private int id = -1;
    private int nextId;
    private long sentAt;

    boolean isPending() {
        return id != -1;
    }

    boolean isPendingOn(Screen current) {
        return isPending() && current == screen;
    }

    int start(Screen from) {
        screen = from;
        id = nextId++;
        sentAt = System.nanoTime();
        return id;
    }

    /** Shows the server's message, if any. Returns false when {@code requestId} does not match the pending request. */
    boolean complete(int requestId, String message) {
        if (requestId != id) {
            return false;
        }
        clear();
        if (!message.isEmpty()) {
            ScreenErrorMessage.show(Component.translatable(message));
        }
        return true;
    }

    /** Abandons the request when its screen closes or the server stops answering. */
    void tick(Minecraft client) {
        if (client.getConnection() == null) {
            clear();
            nextId = 0;
        } else if (isPending() && (client.gui.screen() != screen || System.nanoTime() - sentAt > TIMEOUT_NANOS)) {
            clear();
        }
    }

    private void clear() {
        id = -1;
        screen = null;
    }
}
