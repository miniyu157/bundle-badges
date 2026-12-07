package dev.bundlebadges.client;

import com.mojang.blaze3d.platform.InputConstants;
import dev.bundlebadges.client.config.ClientConfig;
import dev.bundlebadges.network.BundleSortRequest;
import dev.bundlebadges.network.BundleSortResult;
import dev.bundlebadges.sorting.BundleSorting;
import java.util.HashSet;
import java.util.Set;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonInfo;
import net.minecraft.network.HashedStack;

public final class BundleSortInput {
    private static final Set<Integer> CONSUMED_MOUSE_BUTTONS = new HashSet<>();
    private static final PendingRequest PENDING = new PendingRequest();
    // Repeats and the release of a key press that triggered sorting are consumed along with the press.
    private static InputConstants.Key latchedKey;
    private static Screen latchedScreen;

    private BundleSortInput() {
    }

    public static void initialize() {
        ClientPlayNetworking.registerGlobalReceiver(BundleSortResult.TYPE, (result, context) ->
                context.client().execute(() -> PENDING.complete(result.requestId(), result.error())));
        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            PENDING.tick(client);
            if (client.getConnection() == null) {
                CONSUMED_MOUSE_BUTTONS.clear();
            }
            if (client.getConnection() == null || client.gui.screen() != latchedScreen) {
                releaseLatch();
            }
        });
    }

    public static boolean onKeyPress(long window, int action, KeyEvent event) {
        Minecraft client = Minecraft.getInstance();
        if (window != client.getWindow().handle() || KeyBindings.SORT_BUNDLE.isUnbound()
                || KeyMappingHelper.getBoundKeyOf(KeyBindings.SORT_BUNDLE).getType() != InputConstants.Type.KEYBOARD
                || !KeyBindings.SORT_BUNDLE.matches(event)) {
            return false;
        }
        InputConstants.Key key = InputConstants.getKey(event);
        boolean latched = key.equals(latchedKey);
        if (action == InputConstants.RELEASE) {
            if (latched) {
                releaseLatch();
            }
            return latched;
        }
        if (action == InputConstants.REPEAT) {
            if (!latched || client.gui.screen() != latchedScreen) {
                return false;
            }
            if (findTarget(client) == null) {
                releaseLatch();
                return false;
            }
            return true;
        }
        if (action != InputConstants.PRESS) {
            return false;
        }
        HoveredSlot target = findTarget(client);
        if (target == null) {
            return false;
        }
        latchedKey = key;
        latchedScreen = target.screen();
        send(client, target);
        return true;
    }

    public static boolean onButton(long window, MouseButtonInfo button, int action) {
        Minecraft client = Minecraft.getInstance();
        if (window != client.getWindow().handle()) {
            return false;
        }
        int code = button.button();
        if (action == InputConstants.RELEASE) {
            return CONSUMED_MOUSE_BUTTONS.remove(code);
        }
        if (action != InputConstants.PRESS || KeyBindings.SORT_BUNDLE.isUnbound()) {
            return false;
        }
        InputConstants.Key bound = KeyMappingHelper.getBoundKeyOf(KeyBindings.SORT_BUNDLE);
        if (bound.getType() != InputConstants.Type.MOUSE || bound.getValue() != code) {
            return false;
        }
        HoveredSlot target = findTarget(client);
        if (target == null) {
            return false;
        }
        CONSUMED_MOUSE_BUTTONS.add(code);
        send(client, target);
        return true;
    }

    private static HoveredSlot findTarget(Minecraft client) {
        Screen screen = client.gui.screen();
        if (!ClientConfig.bundleSortingEnabled() || screen != null && screen.isInputCaptured()) {
            return null;
        }
        HoveredSlot hovered = HoveredSlot.find(client);
        if (hovered == null || !BundleSorting.isSortable(hovered.slot().getItem())
                || !ClientPlayNetworking.canSend(BundleSortRequest.TYPE)) {
            return null;
        }
        return hovered;
    }

    private static void send(Minecraft client, HoveredSlot target) {
        if (PENDING.isPending()) {
            return;
        }
        var menu = target.menu();
        int requestId = PENDING.start(target.screen());
        ClientPlayNetworking.send(new BundleSortRequest(requestId, menu.containerId, menu.getStateId(), target.slotId(),
                HashedStack.create(target.slot().getItem(), client.getConnection().decoratedHashOpsGenenerator())));
    }

    private static void releaseLatch() {
        latchedKey = null;
        latchedScreen = null;
    }
}
