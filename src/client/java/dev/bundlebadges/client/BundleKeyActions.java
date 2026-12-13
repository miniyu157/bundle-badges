package dev.bundlebadges.client;

import com.mojang.blaze3d.platform.InputConstants;
import dev.bundlebadges.bundle.BundleStacks;
import dev.bundlebadges.client.compat.InventoryProfilesCompat;
import dev.bundlebadges.client.config.ClientConfig;
import dev.bundlebadges.gathering.GatherScope;
import dev.bundlebadges.network.BundleDumpRequest;
import dev.bundlebadges.network.BundleGatherRequest;
import dev.bundlebadges.network.BundleGatherResult;
import dev.bundlebadges.network.BundleSortRequest;
import dev.bundlebadges.network.BundleSortResult;
import dev.bundlebadges.network.CarriedBundleGatherRequest;
import dev.bundlebadges.network.CarriedBundleSortRequest;
import java.util.OptionalLong;
import java.util.function.IntFunction;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonInfo;
import net.minecraft.network.HashedStack;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.world.item.ItemStack;

/**
 * Bundle sorting and transfers act on the bundle on the cursor when it holds a non-empty one, and on the hovered
 * bundle otherwise.
 */
public final class BundleKeyActions {
    private static final BundleKeyAction SORT = new BundleKeyAction(KeyBindings.SORT_BUNDLE,
            ClientConfig::bundleSortingEnabled, (client, shifted) -> sortTarget(client));
    private static final BundleKeyAction GATHER = new BundleKeyAction(KeyBindings.GATHER_BUNDLE,
            ClientConfig::bundleGatheringEnabled, BundleKeyActions::transferTarget);

    private BundleKeyActions() {
    }

    public static void initialize() {
        ClientPlayNetworking.registerGlobalReceiver(BundleSortResult.TYPE, (result, context) ->
                context.client().execute(() -> SORT.complete(result.requestId(), result.error())));
        ClientPlayNetworking.registerGlobalReceiver(BundleGatherResult.TYPE, (result, context) ->
                context.client().execute(() -> GATHER.complete(result.requestId(), result.message())));
        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            SORT.tick(client);
            GATHER.tick(client);
        });
    }

    public static boolean onKeyPress(long window, int action, KeyEvent event) {
        if (action != InputConstants.PRESS) {
            return GATHER.onKeyPress(window, action, event, false) || SORT.onKeyPress(window, action, event, false);
        }
        if (BundleKeyAction.hasAdditionalShift(event)) {
            return GATHER.onKeyPress(window, action, event, true) || SORT.onKeyPress(window, action, event, false);
        }
        return SORT.onKeyPress(window, action, event, false) || GATHER.onKeyPress(window, action, event, false);
    }

    public static boolean onButton(long window, MouseButtonInfo button, int action) {
        if (action != InputConstants.PRESS || button.hasShiftDown()) {
            return GATHER.onButton(window, button, action, button.hasShiftDown())
                    || SORT.onButton(window, button, action, false);
        }
        return SORT.onButton(window, button, action, false) || GATHER.onButton(window, button, action, false);
    }

    // A carried bundle is sorted wherever the cursor is.
    private static BundleKeyAction.Target sortTarget(Minecraft client) {
        var screen = HoveredSlot.activeScreen(client);
        if (screen == null) {
            return null;
        }
        var menu = screen.getMenu();
        ItemStack carried = menu.getCarried();
        if (BundleStacks.isSingleNonEmptyBundle(carried)) {
            HashedStack hash = hash(client, carried);
            return target(screen, CarriedBundleSortRequest.TYPE, requestId ->
                    new CarriedBundleSortRequest(requestId, menu.containerId, menu.getStateId(), hash));
        }
        HoveredSlot hovered = HoveredSlot.find(client);
        if (hovered == null || !BundleStacks.isSingleNonEmptyBundle(hovered.slot().getItem())) {
            return null;
        }
        HashedStack hash = hash(client, hovered.slot().getItem());
        return target(screen, BundleSortRequest.TYPE, requestId ->
                new BundleSortRequest(requestId, menu.containerId, menu.getStateId(), hovered.slotId(), hash));
    }

    private static BundleKeyAction.Target transferTarget(Minecraft client, boolean dump) {
        HoveredSlot hovered = HoveredSlot.find(client);
        if (hovered == null) {
            return null;
        }
        var menu = hovered.menu();
        ItemStack carried = menu.getCarried();
        boolean fromCarried = BundleStacks.isSingleNonEmptyBundle(carried);
        ItemStack bundle = fromCarried ? carried : hovered.slot().getItem();
        OptionalLong locked = InventoryProfilesCompat.lockedSlots();
        if (!BundleStacks.isSingleNonEmptyBundle(bundle)
                || !GatherScope.supports(menu, hovered.slot(), client.player)
                || locked.isEmpty() && hovered.slot().container == client.player.getInventory()) {
            return null;
        }
        HashedStack hash = hash(client, bundle);
        long lockedSlots = locked.orElse(0);
        boolean ignoreDurability = ClientConfig.ignoreDurability();
        if (dump) {
            return target(hovered.screen(), BundleDumpRequest.TYPE, requestId ->
                    new BundleDumpRequest(requestId, menu.containerId, menu.getStateId(), hovered.slotId(), fromCarried,
                            hash, lockedSlots, ignoreDurability));
        }
        if (fromCarried) {
            return target(hovered.screen(), CarriedBundleGatherRequest.TYPE, requestId ->
                    new CarriedBundleGatherRequest(requestId, menu.containerId, menu.getStateId(), hovered.slotId(),
                            hash, lockedSlots, ignoreDurability));
        }
        return target(hovered.screen(), BundleGatherRequest.TYPE, requestId ->
                new BundleGatherRequest(requestId, menu.containerId, menu.getStateId(), hovered.slotId(), hash,
                        lockedSlots, ignoreDurability));
    }

    private static BundleKeyAction.Target target(Screen screen, CustomPacketPayload.Type<?> type,
                                                 IntFunction<CustomPacketPayload> request) {
        return ClientPlayNetworking.canSend(type) ? new BundleKeyAction.Target(screen, request) : null;
    }

    private static HashedStack hash(Minecraft client, ItemStack stack) {
        return HashedStack.create(stack, client.getConnection().decoratedHashOpsGenenerator());
    }
}
