package dev.bundlebadges.client;

import com.mojang.blaze3d.platform.InputConstants;
import dev.bundlebadges.BundleBadges;
import dev.bundlebadges.badge.BadgeData;
import dev.bundlebadges.badge.BadgeTarget;
import dev.bundlebadges.client.config.ClientConfig;
import dev.bundlebadges.client.mixin.ContainerScreenAccess;
import dev.bundlebadges.network.BadgeRequest;
import dev.bundlebadges.network.BadgeResult;
import java.util.HashSet;
import java.util.Set;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.inventory.CreativeModeInventoryScreen;
import net.minecraft.client.input.MouseButtonInfo;
import net.minecraft.network.HashedStack;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.inventory.Slot;

public final class BadgeInput {
    private static final Set<Integer> HELD_BUTTONS = new HashSet<>();
    private static final Set<Integer> CONSUMED_BUTTONS = new HashSet<>();
    private static KeyMapping modifier;
    private static Screen pendingScreen;
    private static int pendingRequest = -1;
    private static int nextRequest;
    private static long sentAt;

    private BadgeInput() {
    }

    public static void initialize() {
        modifier = KeyMappingHelper.registerKeyMapping(new KeyMapping(
                "key.bundle_badges.edit", InputConstants.KEY_LALT,
                KeyMapping.Category.register(Identifier.fromNamespaceAndPath(BundleBadges.MOD_ID, "main"))));
        ClientPlayNetworking.registerGlobalReceiver(BadgeResult.TYPE, (result, context) ->
                context.client().execute(() -> {
                    if (result.requestId() == pendingRequest) {
                        pendingRequest = -1;
                        pendingScreen = null;
                        if (!result.error().isEmpty()) {
                            ScreenErrorMessage.show(Component.translatable(result.error()));
                        }
                    }
                }));
        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            if (client.getConnection() == null) {
                pendingRequest = -1;
                pendingScreen = null;
                nextRequest = 0;
                HELD_BUTTONS.clear();
                CONSUMED_BUTTONS.clear();
            } else if (pendingRequest != -1 && (client.gui.screen() != pendingScreen
                    || System.nanoTime() - sentAt > 10_000_000_000L)) {
                pendingRequest = -1;
                pendingScreen = null;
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
        Screen screen = client.gui.screen();
        if (pendingRequest != -1 && screen == pendingScreen) {
            CONSUMED_BUTTONS.add(code);
            return true;
        }
        if (code != InputConstants.MOUSE_BUTTON_RIGHT || anotherHeld || modifier == null
                || !(screen instanceof AbstractContainerScreen<?> container)
                || screen instanceof CreativeModeInventoryScreen || client.gui.overlay() != null
                || client.player == null || client.player.isCreative() || client.player.isSpectator()) {
            return false;
        }
        var bound = KeyMappingHelper.getBoundKeyOf(modifier);
        if (bound.getType() != InputConstants.Type.KEYBOARD || modifier.isUnbound()
                || !InputConstants.isKeyDown(bound.getValue())) {
            return false;
        }
        ContainerScreenAccess access = (ContainerScreenAccess) container;
        if (access.bundleBadges$isQuickCrafting()) {
            return false;
        }
        Slot slot = access.bundleBadges$getSlot(client.mouseHandler.getScaledXPos(client.getWindow()),
                client.mouseHandler.getScaledYPos(client.getWindow()));
        if (slot == null || !slot.isActive() || slot.isFake()) {
            return false;
        }
        var target = BadgeTarget.of(slot.getItem());
        if (target.isEmpty()) {
            return false;
        }
        CONSUMED_BUTTONS.add(code);
        var menu = container.getMenu();
        if (!ClientConfig.badgeEditingEnabled(target.orElseThrow())) {
            if (!menu.getCarried().isEmpty()) {
                ScreenErrorMessage.show(Component.translatable("bundle_badges.error.disabled"));
                return true;
            }
            if (!slot.getItem().has(BadgeData.COMPONENT)) {
                return true;
            }
        }
        if (!ClientPlayNetworking.canSend(BadgeRequest.TYPE)) {
            ScreenErrorMessage.show(Component.translatable("bundle_badges.error.unsupported"));
            return true;
        }
        int slotId = menu.slots.indexOf(slot);
        var hasher = client.getConnection().decoratedHashOpsGenenerator();
        pendingRequest = nextRequest++;
        pendingScreen = screen;
        sentAt = System.nanoTime();
        ClientPlayNetworking.send(new BadgeRequest(pendingRequest, menu.containerId, menu.getStateId(), slotId,
                HashedStack.create(slot.getItem(), hasher), HashedStack.create(menu.getCarried(), hasher)));
        return true;
    }
}
