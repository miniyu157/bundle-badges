package dev.bundlebadges.client;

//? if >=26.3 {
import static org.lwjgl.sdl.SDLKeycode.SDL_KMOD_LSHIFT;
import static org.lwjgl.sdl.SDLKeycode.SDL_KMOD_RSHIFT;
//? }

import com.mojang.blaze3d.platform.InputConstants;
import java.util.HashSet;
import java.util.Set;
import java.util.function.BiFunction;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import java.util.function.IntFunction;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonInfo;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/** A rebindable key that asks the server to modify the bundle on or under the cursor. */
final class BundleKeyAction {
    /** The screen a key press acts in, the request it sends there, and an optional callback with the reply message. */
    record Target(Screen screen, IntFunction<CustomPacketPayload> request, Consumer<String> onComplete) {
        Target(Screen screen, IntFunction<CustomPacketPayload> request) {
            this(screen, request, null);
        }
    }

    private final KeyMapping key;
    private final BooleanSupplier enabled;
    private final BiFunction<Minecraft, Boolean, Target> targets;
    private final Set<Integer> consumedMouseButtons = new HashSet<>();
    private final PendingRequest pending = new PendingRequest();
    private Consumer<String> pendingComplete;
    // Repeats and the release of a key press that triggered the action are consumed along with the press.
    private InputConstants.Key latchedKey;
    private Screen latchedScreen;

    /** {@code targets} returns null when the key should be left to the game. */
    BundleKeyAction(KeyMapping key, BooleanSupplier enabled, BiFunction<Minecraft, Boolean, Target> targets) {
        this.key = key;
        this.enabled = enabled;
        this.targets = targets;
    }

    //? if >=26.3 {
    static boolean hasAdditionalShift(KeyEvent event) {
        return switch (event.key()) {
            case InputConstants.KEY_LSHIFT -> (event.modifiers() & SDL_KMOD_RSHIFT) != 0;
            case InputConstants.KEY_RSHIFT -> (event.modifiers() & SDL_KMOD_LSHIFT) != 0;
            default -> event.hasShiftDown();
        };
    }
    //? } else {
    /*static boolean hasAdditionalShift(KeyEvent event) {
        return hasAdditionalShift(event, key -> InputConstants.isKeyDown(Minecraft.getInstance().getWindow(), key));
    }

    static boolean hasAdditionalShift(KeyEvent event, java.util.function.IntPredicate down) {
        return switch (event.key()) {
            case InputConstants.KEY_LSHIFT -> down.test(InputConstants.KEY_RSHIFT);
            case InputConstants.KEY_RSHIFT -> down.test(InputConstants.KEY_LSHIFT);
            default -> event.hasShiftDown();
        };
    }
    *///? }

    void complete(int requestId, String message) {
        if (!pending.complete(requestId, message)) {
            return;
        }
        Consumer<String> onComplete = pendingComplete;
        pendingComplete = null;
        if (onComplete != null) {
            onComplete.accept(message);
        }
    }

    void tick(Minecraft client) {
        pending.tick(client);
        if (!pending.isPending()) {
            pendingComplete = null;
        }
        if (client.getConnection() == null) {
            consumedMouseButtons.clear();
        }
        if (client.getConnection() == null || client.gui.screen() != latchedScreen) {
            releaseLatch();
        }
    }

    boolean onKeyPress(long window, int action, KeyEvent event, boolean shifted) {
        Minecraft client = Minecraft.getInstance();
        if (window != client.getWindow().handle() || key.isUnbound()
                //? if >=26.3 {
                || KeyMappingHelper.getBoundKeyOf(key).getType() != InputConstants.Type.KEYBOARD
                //? } else {
                /*|| KeyMappingHelper.getBoundKeyOf(key).getType() != InputConstants.Type.KEYSYM
                *///? }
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
            return latched && client.gui.screen() == latchedScreen;
        }
        if (action != InputConstants.PRESS) {
            return false;
        }
        Target target = findTarget(client, shifted);
        if (target == null) {
            return false;
        }
        latchedKey = pressed;
        latchedScreen = target.screen();
        send(target);
        return true;
    }

    boolean onButton(long window, MouseButtonInfo button, int action, boolean shifted) {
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
        Target target = findTarget(client, shifted);
        if (target == null) {
            return false;
        }
        consumedMouseButtons.add(code);
        send(target);
        return true;
    }

    private Target findTarget(Minecraft client, boolean shifted) {
        Screen screen = client.gui.screen();
        //? if >=26.3 {
        if (!enabled.getAsBoolean() || screen != null && screen.isInputCaptured()) {
        //? } else {
        /*if (!enabled.getAsBoolean() || screen != null && screen.getFocused() instanceof net.minecraft.client.gui.components.EditBox edit && edit.isFocused()) {
        *///? }
            return null;
        }
        return targets.apply(client, shifted);
    }

    private void send(Target target) {
        if (pending.isPending()) {
            return;
        }
        pendingComplete = target.onComplete();
        ClientPlayNetworking.send(target.request().apply(pending.start(target.screen())));
    }

    private void releaseLatch() {
        latchedKey = null;
        latchedScreen = null;
    }
}
