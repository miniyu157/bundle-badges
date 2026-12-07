package dev.bundlebadges.client;

import com.mojang.blaze3d.platform.InputConstants;
import java.util.HashSet;
import java.util.Set;
import java.util.function.BooleanSupplier;
import java.util.function.Predicate;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonInfo;
import net.minecraft.network.HashedStack;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/** A rebindable key that asks the server to modify the bundle under the cursor. */
final class BundleKeyAction {
    @FunctionalInterface
    interface RequestFactory {
        CustomPacketPayload create(int requestId, int containerId, int stateId, int slotId, HashedStack target);
    }

    private final KeyMapping key;
    private final BooleanSupplier enabled;
    private final Predicate<HoveredSlot> accepts;
    private final CustomPacketPayload.Type<?> requestType;
    private final RequestFactory requests;
    private final Set<Integer> consumedMouseButtons = new HashSet<>();
    private final PendingRequest pending = new PendingRequest();
    // Repeats and the release of a key press that triggered the action are consumed along with the press.
    private InputConstants.Key latchedKey;
    private Screen latchedScreen;

    BundleKeyAction(KeyMapping key, BooleanSupplier enabled, Predicate<HoveredSlot> accepts,
                    CustomPacketPayload.Type<?> requestType, RequestFactory requests) {
        this.key = key;
        this.enabled = enabled;
        this.accepts = accepts;
        this.requestType = requestType;
        this.requests = requests;
    }

    void complete(int requestId, String error) {
        pending.complete(requestId, error);
    }

    void tick(Minecraft client) {
        pending.tick(client);
        if (client.getConnection() == null) {
            consumedMouseButtons.clear();
        }
        if (client.getConnection() == null || client.gui.screen() != latchedScreen) {
            releaseLatch();
        }
    }

    boolean onKeyPress(long window, int action, KeyEvent event) {
        Minecraft client = Minecraft.getInstance();
        if (window != client.getWindow().handle() || key.isUnbound()
                || KeyMappingHelper.getBoundKeyOf(key).getType() != InputConstants.Type.KEYBOARD
                || !key.matches(event)) {
            return false;
        }
        InputConstants.Key pressed = InputConstants.getKey(event);
        boolean latched = pressed.equals(latchedKey);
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
        latchedKey = pressed;
        latchedScreen = target.screen();
        send(client, target);
        return true;
    }

    boolean onButton(long window, MouseButtonInfo button, int action) {
        Minecraft client = Minecraft.getInstance();
        if (window != client.getWindow().handle()) {
            return false;
        }
        int code = button.button();
        if (action == InputConstants.RELEASE) {
            return consumedMouseButtons.remove(code);
        }
        if (action != InputConstants.PRESS || key.isUnbound()) {
            return false;
        }
        InputConstants.Key bound = KeyMappingHelper.getBoundKeyOf(key);
        if (bound.getType() != InputConstants.Type.MOUSE || bound.getValue() != code) {
            return false;
        }
        HoveredSlot target = findTarget(client);
        if (target == null) {
            return false;
        }
        consumedMouseButtons.add(code);
        send(client, target);
        return true;
    }

    private HoveredSlot findTarget(Minecraft client) {
        Screen screen = client.gui.screen();
        if (!enabled.getAsBoolean() || screen != null && screen.isInputCaptured()) {
            return null;
        }
        HoveredSlot hovered = HoveredSlot.find(client);
        if (hovered == null || !accepts.test(hovered) || !ClientPlayNetworking.canSend(requestType)) {
            return null;
        }
        return hovered;
    }

    private void send(Minecraft client, HoveredSlot target) {
        if (pending.isPending()) {
            return;
        }
        var menu = target.menu();
        int requestId = pending.start(target.screen());
        ClientPlayNetworking.send(requests.create(requestId, menu.containerId, menu.getStateId(), target.slotId(),
                HashedStack.create(target.slot().getItem(), client.getConnection().decoratedHashOpsGenenerator())));
    }

    private void releaseLatch() {
        latchedKey = null;
        latchedScreen = null;
    }
}
