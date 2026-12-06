package dev.bundlebadges.network;

import dev.bundlebadges.badge.BadgeData;
import dev.bundlebadges.badge.BadgeExchange;
import dev.bundlebadges.badge.BadgeTarget;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.network.HashedPatchMap;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.HashOps;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

public final class BadgeNetworking {
    private static final Map<ServerPlayer, Integer> LAST_REQUEST = new WeakHashMap<>();

    private BadgeNetworking() {
    }

    public static void initialize() {
        PayloadTypeRegistry.serverboundPlay().register(BadgeRequest.TYPE, BadgeRequest.STREAM_CODEC);
        PayloadTypeRegistry.clientboundPlay().register(BadgeResult.TYPE, BadgeResult.STREAM_CODEC);
        ServerPlayNetworking.registerGlobalReceiver(BadgeRequest.TYPE, (request, context) ->
                context.server().execute(() -> handle(context.player(), request)));
    }

    private static void handle(ServerPlayer player, BadgeRequest request) {
        String error = edit(player, request);
        if (!error.isEmpty()) {
            player.containerMenu.broadcastFullState();
        }
        ServerPlayNetworking.send(player, new BadgeResult(request.requestId(), error));
    }

    public static String edit(ServerPlayer player, BadgeRequest request) {
        AbstractContainerMenu menu = player.containerMenu;
        Integer previous = LAST_REQUEST.get(player);
        if (request.requestId() < 0 || previous != null && request.requestId() <= previous) {
            return "bundle_badges.error.stale";
        }
        LAST_REQUEST.put(player, request.requestId());
        if (player.isCreative() || player.isSpectator() || player.isDeadOrDying()) {
            return "bundle_badges.error.unsupported";
        }
        if (menu.containerId != request.containerId() || menu.getStateId() != request.stateId()
                || !menu.stillValid(player)) {
            return "bundle_badges.error.stale";
        }
        if (request.slotId() < 0 || request.slotId() >= menu.slots.size()) {
            return "bundle_badges.error.invalid";
        }
        Slot slot = menu.getSlot(request.slotId());
        ItemStack target = slot.getItem();
        if (!slot.isActive() || slot.isFake() || !slot.allowModification(player)
                || BadgeTarget.of(target).isEmpty() || target.getCount() != 1) {
            return "bundle_badges.error.invalid";
        }
        var hashOps = player.registryAccess().createSerializationContext(HashOps.CRC32C_INSTANCE);
        HashedPatchMap.HashGenerator hasher = component -> component.encodeValue(hashOps).getOrThrow().asInt();
        if (!request.target().matches(target, hasher) || !request.carried().matches(menu.getCarried(), hasher)) {
            return "bundle_badges.error.stale";
        }
        if (!menu.getCarried().isEmpty() && !BadgeData.canUseAsBadge(menu.getCarried())) {
            return "bundle_badges.error.invalid_badge";
        }
        Inventory inventory = player.getInventory();
        List<ItemStack> items = inventory.getNonEquipmentItems();
        int excludedSlot = slot.container == inventory ? slot.getContainerSlot() : -1;
        var planned = BadgeExchange.plan(target, menu.getCarried(), items, excludedSlot);
        if (planned.isEmpty()) {
            return "bundle_badges.error.no_space";
        }
        BadgeExchange.Plan plan = planned.get();
        if (!slot.mayPlace(plan.target())) {
            return "bundle_badges.error.invalid";
        }
        for (int index = 0; index < items.size(); index++) {
            if (index != excludedSlot && !ItemStack.matches(items.get(index), plan.inventory().get(index))) {
                inventory.setItem(index, plan.inventory().get(index));
            }
        }
        slot.setByPlayer(plan.target(), target);
        menu.setCarried(plan.carried());
        inventory.setChanged();
        player.resetLastActionTime();
        menu.broadcastChanges();
        if (menu != player.inventoryMenu) {
            player.inventoryMenu.broadcastChanges();
        }
        return "";
    }
}
