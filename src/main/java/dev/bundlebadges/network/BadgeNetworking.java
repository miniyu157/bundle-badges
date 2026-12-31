package dev.bundlebadges.network;

import dev.bundlebadges.badge.BadgeData;
import dev.bundlebadges.badge.BadgeExchange;
import dev.bundlebadges.badge.BadgeTarget;
import java.util.List;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ItemStackTemplate;

public final class BadgeNetworking {
    private static final String INVALID = "bundle_badges.error.invalid";
    private static final SlotRequests REQUESTS = new SlotRequests("bundle_badges.error.unsupported", INVALID);

    private BadgeNetworking() {
    }

    public static void initialize() {
        PayloadTypeRegistry.serverboundPlay().register(BadgeRequest.TYPE, BadgeRequest.STREAM_CODEC);
        PayloadTypeRegistry.serverboundPlay().register(BadgeRetrieveRequest.TYPE, BadgeRetrieveRequest.STREAM_CODEC);
        PayloadTypeRegistry.clientboundPlay().register(BadgeResult.TYPE, BadgeResult.STREAM_CODEC);
        ServerPlayNetworking.registerGlobalReceiver(BadgeRequest.TYPE, (request, context) ->
                context.server().execute(() -> handle(context.player(), request)));
        ServerPlayNetworking.registerGlobalReceiver(BadgeRetrieveRequest.TYPE, (request, context) ->
                context.server().execute(() -> handleRetrieve(context.player(), request)));
    }

    private static void handle(ServerPlayer player, BadgeRequest request) {
        String error = edit(player, request);
        if (!error.isEmpty()) {
            player.containerMenu.broadcastFullState();
        }
        ServerPlayNetworking.send(player, new BadgeResult(request.requestId(), error));
    }

    private static void handleRetrieve(ServerPlayer player, BadgeRetrieveRequest request) {
        String error = retrieve(player, request);
        if (!error.isEmpty()) {
            player.containerMenu.broadcastFullState();
        }
        ServerPlayNetworking.send(player, new BadgeResult(request.requestId(), error));
    }

    private static String edit(ServerPlayer player, BadgeRequest request) {
        String error = REQUESTS.check(player, request.requestId(), request.containerId(), request.stateId(),
                request.slotId(), request.target());
        if (!error.isEmpty()) {
            return error;
        }
        AbstractContainerMenu menu = player.containerMenu;
        ItemStack carried = menu.getCarried();
        if (!SlotRequests.matches(player, request.carried(), carried)) {
            return SlotRequests.STALE;
        }
        Slot slot = menu.getSlot(request.slotId());
        ItemStack target = slot.getItem();
        if (!BadgeTarget.is(target) || target.getCount() != 1) {
            return INVALID;
        }
        if (!carried.isEmpty()) {
            String rejection = BadgeData.badgeRejectionError(carried);
            if (!rejection.isEmpty()) {
                return rejection;
            }
        }
        ItemStackTemplate currentBadge = target.get(BadgeData.COMPONENT);
        if (carried.isEmpty() && currentBadge == null) {
            return "";
        }
        if (!carried.isEmpty() && currentBadge != null
                && ItemStack.isSameItemSameComponents(currentBadge.create(), carried)
                && !BadgeExchange.canMergeRetrieve(currentBadge, carried)) {
            return "";
        }
        Inventory inventory = player.getInventory();
        List<ItemStack> items = inventory.getNonEquipmentItems();
        int excludedSlot = slot.container == inventory ? slot.getContainerSlot() : -1;
        var planned = BadgeExchange.plan(target, carried, items, excludedSlot);
        if (planned.isEmpty()) {
            return "bundle_badges.error.no_space";
        }
        BadgeExchange.Plan plan = planned.get();
        if (!slot.mayPlace(plan.target())) {
            return INVALID;
        }
        for (int index = 0; index < items.size(); index++) {
            if (index != excludedSlot && !ItemStack.matches(items.get(index), plan.inventory().get(index))) {
                inventory.setItem(index, plan.inventory().get(index));
            }
        }
        slot.setByPlayer(plan.target(), target);
        menu.setCarried(plan.carried());
        inventory.setChanged();
        SlotRequests.broadcastChanges(player);
        return "";
    }

    private static String retrieve(ServerPlayer player, BadgeRetrieveRequest request) {
        String error = REQUESTS.check(player, request.requestId(), request.containerId(), request.stateId(),
                request.slotId(), request.target());
        if (!error.isEmpty()) {
            return error;
        }
        AbstractContainerMenu menu = player.containerMenu;
        ItemStack carried = menu.getCarried();
        if (!SlotRequests.matches(player, request.carried(), carried)) {
            return SlotRequests.STALE;
        }
        Slot slot = menu.getSlot(request.slotId());
        ItemStack target = slot.getItem();
        if (!BadgeTarget.is(target) || target.getCount() != 1) {
            return INVALID;
        }
        if (!target.has(BadgeData.COMPONENT)) {
            return "";
        }
        Inventory inventory = player.getInventory();
        List<ItemStack> items = inventory.getNonEquipmentItems();
        int excludedSlot = slot.container == inventory ? slot.getContainerSlot() : -1;
        var planned = BadgeExchange.planRetrieve(target, carried, items, excludedSlot);
        if (planned.isEmpty()) {
            return "bundle_badges.error.no_space";
        }
        BadgeExchange.Plan plan = planned.get();
        if (!slot.mayPlace(plan.target())) {
            return INVALID;
        }
        for (int index = 0; index < items.size(); index++) {
            if (index != excludedSlot && !ItemStack.matches(items.get(index), plan.inventory().get(index))) {
                inventory.setItem(index, plan.inventory().get(index));
            }
        }
        slot.setByPlayer(plan.target(), target);
        menu.setCarried(plan.carried());
        inventory.setChanged();
        SlotRequests.broadcastChanges(player);
        return "";
    }
}
