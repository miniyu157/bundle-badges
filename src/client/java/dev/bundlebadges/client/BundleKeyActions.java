package dev.bundlebadges.client;

import com.mojang.blaze3d.platform.InputConstants;
import dev.bundlebadges.badge.BadgeData;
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
import dev.bundlebadges.network.ContainerDepositRequest;
import dev.bundlebadges.network.PortableDepositRequest;
import dev.bundlebadges.network.PortableTransferRequest;
import dev.bundlebadges.network.StorageSortRequest;
import dev.bundlebadges.network.StorageTransferRequest;
import java.util.Optional;
import java.util.OptionalLong;
import java.util.function.BiFunction;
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
    private static final String CONFIRM_DUMP_ALL = "bundle_badges.confirm.dump_all";
    private static final String CONFIRM_DUMP_ALL_EMPTY = "bundle_badges.confirm.dump_all_empty";
    private static final BundleKeyAction SORT = new BundleKeyAction(KeyBindings.SORT_BUNDLE,
            ClientConfig::bundleSortingEnabled, (client, shifted) -> sortTarget(client));
    private static final BundleKeyAction GATHER = new BundleKeyAction(KeyBindings.GATHER_BUNDLE,
            ClientConfig::bundleGatheringEnabled, BundleKeyActions::transferTarget);
    private static PendingDumpAll pendingDumpAll;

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
            prunePendingDumpAll(client);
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
        pendingDumpAll = null;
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
        boolean allowEmptyCarried = !dump && BadgeData.hasBadge(carried);
        boolean carriedBundle = allowEmptyCarried
                ? BundleStacks.isSingleBundle(carried)
                : BundleStacks.isSingleNonEmptyBundle(carried);
        var carriedStorage = carriedBundle ? Optional.<ItemInteractionsCompat.StorageInfo>empty()
                : ItemInteractionsCompat.storage(carried, client.player, allowEmptyCarried);
        boolean carriedPortable = carriedBundle || carriedStorage.isPresent();
        ItemStack hoveredStack = hovered.slot().getItem();
        if (dump && carriedPortable && hovered.slot().allowModification(client.player)
                && ClientPlayNetworking.canSend(PortableDepositRequest.TYPE)) {
            boolean hoveredBundle = BundleStacks.isSingleBundle(hoveredStack);
            var hoveredStorage = hoveredBundle ? Optional.<ItemInteractionsCompat.StorageInfo>empty()
                    : ItemInteractionsCompat.storage(hoveredStack, client.player, true);
            if (hoveredBundle || hoveredStorage.isPresent()) {
                if (blockedEnderTransfer(client, hovered, carriedStorage, hoveredStorage)) {
                    pendingDumpAll = null;
                    return null;
                }
                HashedStack carriedHash = hash(client, carried);
                HashedStack targetHash = hash(client, hoveredStack);
                ItemStack selectionTarget = carriedStorage.isPresent() ? carried.copyWithCount(1)
                        : hoveredStorage.isPresent() ? hoveredStack.copyWithCount(1) : null;
                int containerId = menu.containerId;
                int slotId = hovered.slotId();
                return confirmableDepositTarget(client, hovered, menu, carried, hoveredStack, selectionTarget,
                        (requestId, dumpAll) -> new PortableDepositRequest(requestId, containerId, menu.getStateId(),
                                slotId, carriedHash, targetHash, ignoreDurability, dumpAll));
            }
        }
        if (!dump) {
            pendingDumpAll = null;
        }
        if (carriedPortable && hovered.slot().allowModification(client.player)) {
            boolean hoveredBundle = BundleStacks.isSingleNonEmptyBundle(hoveredStack);
            var hoveredStorage = hoveredBundle ? Optional.<ItemInteractionsCompat.StorageInfo>empty()
                    : ItemInteractionsCompat.storage(hoveredStack, client.player);
            if (hoveredBundle || hoveredStorage.isPresent()) {
                if (blockedEnderTransfer(client, hovered, carriedStorage, hoveredStorage)) {
                    pendingDumpAll = null;
                    return null;
                }
                if (ClientPlayNetworking.canSend(PortableTransferRequest.TYPE)) {
                    pendingDumpAll = null;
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
            pendingDumpAll = null;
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
        boolean allowEmptyHovered = !dump && BadgeData.hasBadge(hoveredStack);
        if (allowEmptyHovered
                ? BundleStacks.isSingleBundle(hoveredStack)
                : BundleStacks.isSingleNonEmptyBundle(hoveredStack)) {
            return bundleTransferTarget(client, hovered, menu, hoveredStack, false, lockedSlots, ignoreDurability, dump);
        }
        if (hovered.slot().allowModification(client.player)) {
            var hoveredStorage = ItemInteractionsCompat.storage(hoveredStack, client.player, allowEmptyHovered);
            if (hoveredStorage.isPresent()) {
                return storageTransferTarget(client, hovered, menu, hoveredStack, hoveredStorage.get(), false,
                        lockedSlots, ignoreDurability, dump);
            }
        }
        pendingDumpAll = null;
        return null;
    }

    private static BundleKeyAction.Target bundleTransferTarget(Minecraft client, HoveredSlot hovered,
                                                               AbstractContainerMenu menu, ItemStack bundle,
                                                               boolean fromCarried, long lockedSlots,
                                                               boolean ignoreDurability, boolean dump) {
        HashedStack hash = hash(client, bundle);
        if (dump) {
            if (ClientPlayNetworking.canSend(ContainerDepositRequest.TYPE)) {
                return confirmableDepositTarget(client, hovered, menu, menu.getCarried(), hovered.slot().getItem(),
                        null, (requestId, dumpAll) -> new ContainerDepositRequest(requestId, menu.containerId,
                                menu.getStateId(), hovered.slotId(), fromCarried, hash, lockedSlots, ignoreDurability,
                                dumpAll));
            }
            pendingDumpAll = null;
            return target(hovered.screen(), BundleDumpRequest.TYPE, requestId ->
                    new BundleDumpRequest(requestId, menu.containerId, menu.getStateId(), hovered.slotId(),
                            fromCarried, hash, lockedSlots, ignoreDurability));
        }
        pendingDumpAll = null;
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
                && hovered.slot().container == client.player.getEnderChestInventory()) {
            pendingDumpAll = null;
            return null;
        }
        ItemStack targetCopy = storageStack.copyWithCount(1);
        HashedStack hash = hash(client, storageStack);
        if (dump && ClientPlayNetworking.canSend(ContainerDepositRequest.TYPE)) {
            return confirmableDepositTarget(client, hovered, menu, menu.getCarried(), hovered.slot().getItem(),
                    targetCopy, (requestId, dumpAll) -> new ContainerDepositRequest(requestId, menu.containerId,
                            menu.getStateId(), hovered.slotId(), storageCarried, hash, lockedSlots, ignoreDurability,
                            dumpAll));
        }
        pendingDumpAll = null;
        if (!ClientPlayNetworking.canSend(StorageTransferRequest.TYPE)) {
            return null;
        }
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

    private static BundleKeyAction.Target confirmableDepositTarget(
            Minecraft client, HoveredSlot hovered, AbstractContainerMenu menu, ItemStack carried,
            ItemStack hoveredStack, ItemStack selectionTarget,
            BiFunction<Integer, Boolean, CustomPacketPayload> requestFactory) {
        ItemStack carriedSnapshot = carried.copy();
        ItemStack targetSnapshot = hoveredStack.copy();
        boolean dumpAll = matchesPendingDumpAll(hovered.screen(), menu, hovered.slotId(), carried, hoveredStack);
        pendingDumpAll = null;
        int containerId = menu.containerId;
        int slotId = hovered.slotId();
        Screen screen = hovered.screen();
        return new BundleKeyAction.Target(screen,
                requestId -> requestFactory.apply(requestId, dumpAll),
                message -> {
                    if (client.player == null) {
                        return;
                    }
                    if (message.equals(CONFIRM_DUMP_ALL) || message.equals(CONFIRM_DUMP_ALL_EMPTY)) {
                        if (client.gui.screen() == screen
                                && client.player.containerMenu == menu
                                && menu.containerId == containerId
                                && slotId >= 0 && slotId < menu.slots.size()
                                && ItemStack.matches(carriedSnapshot, menu.getCarried())
                                && ItemStack.matches(targetSnapshot, menu.getSlot(slotId).getItem())) {
                            pendingDumpAll = new PendingDumpAll(screen, containerId, slotId, carriedSnapshot,
                                    targetSnapshot, System.nanoTime() + ScreenErrorMessage.DURATION_NANOS);
                        }
                        return;
                    }
                    if (dumpAll && message.isEmpty()) {
                        ScreenErrorMessage.clear();
                    }
                    if (selectionTarget != null
                            && (message.isEmpty() || message.startsWith("bundle_badges.message."))) {
                        ItemInteractionsCompat.clearSelectedItem(selectionTarget, client.player);
                    }
                });
    }

    private static BundleKeyAction.Target target(Screen screen, CustomPacketPayload.Type<?> type,
                                                 IntFunction<CustomPacketPayload> request) {
        return ClientPlayNetworking.canSend(type) ? new BundleKeyAction.Target(screen, request) : null;
    }

    private static boolean blockedEnderTransfer(Minecraft client, HoveredSlot hovered,
                                                Optional<ItemInteractionsCompat.StorageInfo> carriedStorage,
                                                Optional<ItemInteractionsCompat.StorageInfo> hoveredStorage) {
        boolean carriedEnder = carriedStorage.isPresent()
                && carriedStorage.get().kind() == ItemInteractionsCompat.StorageKind.ENDER_CHEST;
        boolean hoveredEnder = hoveredStorage.isPresent()
                && hoveredStorage.get().kind() == ItemInteractionsCompat.StorageKind.ENDER_CHEST;
        return carriedEnder && hoveredEnder
                || (carriedEnder || hoveredEnder)
                && hovered.slot().container == client.player.getEnderChestInventory();
    }

    private static boolean matchesPendingDumpAll(Screen screen, AbstractContainerMenu menu, int slotId,
                                                 ItemStack carried, ItemStack target) {
        PendingDumpAll pending = pendingDumpAll;
        return pending != null && pending.matches(screen, menu.containerId, slotId, carried, target, System.nanoTime());
    }

    private static void prunePendingDumpAll(Minecraft client) {
        PendingDumpAll pending = pendingDumpAll;
        if (pending == null) {
            return;
        }
        if (client.getConnection() == null || client.player == null) {
            pendingDumpAll = null;
            return;
        }
        AbstractContainerMenu menu = client.player.containerMenu;
        if (pending.slotId() < 0 || pending.slotId() >= menu.slots.size()
                || !pending.matches(client.gui.screen(), menu.containerId, pending.slotId(), menu.getCarried(),
                        menu.getSlot(pending.slotId()).getItem(), System.nanoTime())) {
            pendingDumpAll = null;
        }
    }

    private static HashedStack hash(Minecraft client, ItemStack stack) {
        return HashedStack.create(stack, client.getConnection().decoratedHashOpsGenenerator());
    }

    record PendingDumpAll(Screen screen, int containerId, int slotId, ItemStack carried, ItemStack target,
                          long expiresAt) {
        boolean matches(Screen currentScreen, int currentContainerId, int currentSlotId,
                        ItemStack currentCarried, ItemStack currentTarget, long now) {
            return now < expiresAt
                    && screen == currentScreen
                    && containerId == currentContainerId
                    && slotId == currentSlotId
                    && ItemStack.matches(carried, currentCarried)
                    && ItemStack.matches(target, currentTarget);
        }
    }
}
