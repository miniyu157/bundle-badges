package dev.bundlebadges.client;

import com.mojang.blaze3d.platform.InputConstants;
import dev.bundlebadges.badge.BadgeData;
import dev.bundlebadges.badge.BadgeTarget;
import dev.bundlebadges.client.config.ClientConfig;
import dev.bundlebadges.network.BadgeRequest;
import dev.bundlebadges.network.BadgeResult;
import java.util.HashSet;
import java.util.Set;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.Minecraft;
import net.minecraft.client.input.MouseButtonInfo;
import net.minecraft.network.HashedStack;
import net.minecraft.network.chat.Component;

public final class BadgeInput {
    private static final Set<Integer> HELD_BUTTONS = new HashSet<>();
    private static final Set<Integer> CONSUMED_BUTTONS = new HashSet<>();
    private static final PendingRequest PENDING = new PendingRequest();

    private BadgeInput() {
    }

    public static void initialize() {
        ClientPlayNetworking.registerGlobalReceiver(BadgeResult.TYPE, (result, context) ->
                context.client().execute(() -> PENDING.complete(result.requestId(), result.error())));
        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            PENDING.tick(client);
            if (client.getConnection() == null) {
                HELD_BUTTONS.clear();
                CONSUMED_BUTTONS.clear();
            }
        });
    }

    public static boolean onButton(long window, MouseButtonInfo button, int action) {
        Minecraft client = Minecraft.getInstance();
        if (window != client.getWindow().handle()) {
            return false;
        }
        int code = button.button();
        boolean anotherHeld = !HELD_BUTTONS.isEmpty();
        if (action == InputConstants.RELEASE) {
            HELD_BUTTONS.remove(code);
            return CONSUMED_BUTTONS.remove(code);
        }
        if (action != InputConstants.PRESS) {
            return false;
        }
        HELD_BUTTONS.add(code);
        if (PENDING.isPendingOn(client.gui.screen())) {
            CONSUMED_BUTTONS.add(code);
            return true;
        }
        if (code != InputConstants.MOUSE_BUTTON_RIGHT || anotherHeld || !isModifierDown()) {
            return false;
        }
        HoveredSlot hovered = HoveredSlot.find(client);
        if (hovered == null || !BadgeTarget.is(hovered.slot().getItem())) {
            return false;
        }
        CONSUMED_BUTTONS.add(code);
        var menu = hovered.menu();
        if (!ClientConfig.badgesEnabled()) {
            if (!menu.getCarried().isEmpty()) {
                ScreenErrorMessage.show(Component.translatable("bundle_badges.error.disabled"));
                return true;
            }
            if (!hovered.slot().getItem().has(BadgeData.COMPONENT)) {
                return true;
            }
        }
        if (!ClientPlayNetworking.canSend(BadgeRequest.TYPE)) {
            ScreenErrorMessage.show(Component.translatable("bundle_badges.error.unsupported"));
            return true;
        }
        var hasher = client.getConnection().decoratedHashOpsGenenerator();
        int requestId = PENDING.start(hovered.screen());
        ClientPlayNetworking.send(new BadgeRequest(requestId, menu.containerId, menu.getStateId(), hovered.slotId(),
                HashedStack.create(hovered.slot().getItem(), hasher), HashedStack.create(menu.getCarried(), hasher)));
        return true;
    }

    private static boolean isModifierDown() {
        var bound = KeyMappingHelper.getBoundKeyOf(KeyBindings.EDIT_BADGE);
        //? if >=26.3 {
        return !KeyBindings.EDIT_BADGE.isUnbound() && bound.getType() == InputConstants.Type.KEYBOARD
                && InputConstants.isKeyDown(bound.getValue());
        //?} else {
        /*return !KeyBindings.EDIT_BADGE.isUnbound() && bound.getType() == InputConstants.Type.KEYSYM
                && InputConstants.isKeyDown(net.minecraft.client.Minecraft.getInstance().getWindow(), bound.getValue());
        *///?}
    }
}
