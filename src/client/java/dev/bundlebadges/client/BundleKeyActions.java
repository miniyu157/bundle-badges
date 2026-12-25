package dev.bundlebadges.client;

import com.mojang.blaze3d.platform.InputConstants;
import dev.bundlebadges.bundle.BundleStacks;
import dev.bundlebadges.client.compat.InventoryProfilesCompat;
import dev.bundlebadges.client.config.ClientConfig;
import dev.bundlebadges.compat.ItemInteractionsCompat;
import dev.bundlebadges.gathering.GatherScope;
import dev.bundlebadges.network.BundleDumpRequest;
import dev.bundlebadges.network.BundleGatherRequest;
import dev.bundlebadges.network.BundleGatherResult;
import dev.bundlebadges.network.BundleSortRequest;
import dev.bundlebadges.network.BundleSortResult;
import dev.bundlebadges.network.CarriedBundleGatherRequest;
import dev.bundlebadges.network.CarriedBundleSortRequest;
import dev.bundlebadges.network.PortableTransferRequest;
import dev.bundlebadges.network.StorageSortRequest;
import dev.bundlebadges.network.StorageTransferRequest;
import java.util.OptionalLong;
import java.util.function.IntFunction;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonInfo;
import net.minecraft.network.HashedStack;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.world.inventory.AbstractContainerMenu;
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

    // A carried bundle or sortable storage item is sorted wherever the cursor is.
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
        if (ItemInteractionsCompat.storage(carried, client.player).isPresent()) {
            return storageSortTarget(client, screen, carried, -1, true);
        }
        HoveredSlot hovered = HoveredSlot.find(client);
        if (hovered == null) {
            return null;
        }
        ItemStack hoveredStack = hovered.slot().getItem();
        if (BundleStacks.isSingleNonEmptyBundle(hoveredStack)) {
            HashedStack hash = hash(client, hoveredStack);
            return target(screen, BundleSortRequest.TYPE, requestId ->
                    new BundleSortRequest(requestId, menu.containerId, menu.getStateId(), hovered.slotId(), hash));
        }
        if (hovered.slot().allowModification(client.player)
                && ItemInteractionsCompat.storage(hoveredStack, client.player).isPresent()) {
            return storageSortTarget(client, screen, hoveredStack, hovered.slotId(), false);
        }
        return null;
    }

    private static BundleKeyAction.Target storageSortTarget(Minecraft client, AbstractContainerScreen<?> screen,
                                                            ItemStack stack, int slotId, boolean carried) {
        if (!ClientPlayNetworking.canSend(StorageSortRequest.TYPE)) {
            return null;
        }
        AbstractContainerMenu menu = screen.getMenu();
        ItemStack targetCopy = stack.copyWithCount(1);
        HashedStack hash = hash(client, stack);
        return new BundleKeyAction.Target(screen,
                requestId -> new StorageSortRequest(requestId, menu.containerId, menu.getStateId(), slotId, carried,
                        hash),
                message -> {
                    if (message.isEmpty() && client.player != null) {
                        ItemInteractionsCompat.clearSelectedItem(targetCopy, client.player);
                    }
                });
    }

    private static BundleKeyAction.Target transferTarget(Minecraft client, boolean dump) {
        HoveredSlot hovered = HoveredSlot.find(client);
        if (hovered == null) {
            return null;
        }
        AbstractContainerMenu menu = hovered.menu();
        if (!GatherScope.supports(menu, hovered.slot(), client.player)) {
            return null;
        }
        boolean ignoreDurability = ClientConfig.ignoreDurability();
        ItemStack carried = menu.getCarried();
        boolean carriedBundle = BundleStacks.isSingleNonEmptyBundle(carried);
        var carriedStorage = carriedBundle ? java.util.Optional.<ItemInteractionsCompat.StorageInfo>empty()
                : ItemInteractionsCompat.storage(carried, client.player);
        boolean carriedPortable = carriedBundle || carriedStorage.isPresent();
        ItemStack hoveredStack = hovered.slot().getItem();
        if (carriedPortable && hovered.slot().allowModification(client.player)) {
            boolean hoveredBundle = BundleStacks.isSingleNonEmptyBundle(hoveredStack);
            var hoveredStorage = hoveredBundle ? java.util.Optional.<ItemInteractionsCompat.StorageInfo>empty()
                    : ItemInteractionsCompat.storage(hoveredStack, client.player);
            if (hoveredBundle || hoveredStorage.isPresent()) {
                boolean carriedEnder = carriedStorage.isPresent()
                        && carriedStorage.get().kind() == ItemInteractionsCompat.StorageKind.ENDER_CHEST;
                boolean hoveredEnder = hoveredStorage.isPresent()
                        && hoveredStorage.get().kind() == ItemInteractionsCompat.StorageKind.ENDER_CHEST;
                if (carriedEnder && hoveredEnder
                        || (carriedEnder || hoveredEnder)
                                && hovered.slot().container == client.player.getEnderChestInventory()) {
                    return null;
                }
                if (ClientPlayNetworking.canSend(PortableTransferRequest.TYPE)) {
                    ItemStack selectionTarget = carriedStorage.isPresent() ? carried.copyWithCount(1)
                            : hoveredStorage.isPresent() ? hoveredStack.copyWithCount(1) : null;
                    HashedStack carriedHash = hash(client, carried);
                    HashedStack targetHash = hash(client, hoveredStack);
                    return new BundleKeyAction.Target(hovered.screen(),
                            requestId -> new PortableTransferRequest(requestId, menu.containerId, menu.getStateId(),
                                    hovered.slotId(), dump, carriedHash, targetHash, ignoreDurability),
                            selectionTarget == null ? null : message -> {
                                if (client.player != null
                                        && (message.isEmpty() || message.startsWith("bundle_badges.message."))) {
                                    ItemInteractionsCompat.clearSelectedItem(selectionTarget, client.player);
                                }
                            });
                }
            }
        }
        OptionalLong locked = InventoryProfilesCompat.lockedSlots();
        if (locked.isEmpty() && hovered.slot().container == client.player.getInventory()) {
            return null;
        }
        long lockedSlots = locked.orElse(0);
        if (carriedBundle) {
            return bundleTransferTarget(client, hovered, menu, carried, true, lockedSlots, ignoreDurability, dump);
        }
        if (carriedStorage.isPresent()) {
            return storageTransferTarget(client, hovered, menu, carried, carriedStorage.get(), true, lockedSlots,
                    ignoreDurability, dump);
        }
        if (BundleStacks.isSingleNonEmptyBundle(hoveredStack)) {
            return bundleTransferTarget(client, hovered, menu, hoveredStack, false, lockedSlots, ignoreDurability, dump);
        }
        if (hovered.slot().allowModification(client.player)) {
            var hoveredStorage = ItemInteractionsCompat.storage(hoveredStack, client.player);
            if (hoveredStorage.isPresent()) {
                return storageTransferTarget(client, hovered, menu, hoveredStack, hoveredStorage.get(), false,
                        lockedSlots, ignoreDurability, dump);
            }
        }
        return null;
    }

    private static BundleKeyAction.Target bundleTransferTarget(Minecraft client, HoveredSlot hovered,
                                                               AbstractContainerMenu menu, ItemStack bundle,
                                                               boolean fromCarried, long lockedSlots,
                                                               boolean ignoreDurability, boolean dump) {
        HashedStack hash = hash(client, bundle);
        if (dump) {
            return target(hovered.screen(), BundleDumpRequest.TYPE, requestId ->
                    new BundleDumpRequest(requestId, menu.containerId, menu.getStateId(), hovered.slotId(),
                            fromCarried, hash, lockedSlots, ignoreDurability));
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

    private static BundleKeyAction.Target storageTransferTarget(Minecraft client, HoveredSlot hovered,
                                                                AbstractContainerMenu menu, ItemStack storageStack,
                                                                ItemInteractionsCompat.StorageInfo storage,
                                                                boolean storageCarried, long lockedSlots,
                                                                boolean ignoreDurability, boolean dump) {
        if (storage.kind() == ItemInteractionsCompat.StorageKind.ENDER_CHEST
                && hovered.slot().container == client.player.getEnderChestInventory()
                || !ClientPlayNetworking.canSend(StorageTransferRequest.TYPE)) {
            return null;
        }
        ItemStack targetCopy = storageStack.copyWithCount(1);
        HashedStack hash = hash(client, storageStack);
        return new BundleKeyAction.Target(hovered.screen(),
                requestId -> new StorageTransferRequest(requestId, menu.containerId, menu.getStateId(),
                        hovered.slotId(), storageCarried, dump, hash, lockedSlots, ignoreDurability),
                message -> {
                    if (client.player != null
                            && (message.isEmpty() || message.startsWith("bundle_badges.message."))) {
                        ItemInteractionsCompat.clearSelectedItem(targetCopy, client.player);
                    }
                });
    }

    private static BundleKeyAction.Target target(Screen screen, CustomPacketPayload.Type<?> type,
                                                 IntFunction<CustomPacketPayload> request) {
        return ClientPlayNetworking.canSend(type) ? new BundleKeyAction.Target(screen, request) : null;
    }

    private static HashedStack hash(Minecraft client, ItemStack stack) {
        return HashedStack.create(stack, client.getConnection().decoratedHashOpsGenenerator());
    }
}
