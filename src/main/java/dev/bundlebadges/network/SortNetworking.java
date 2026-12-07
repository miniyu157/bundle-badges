package dev.bundlebadges.network;

import dev.bundlebadges.bundle.BundleStacks;
import dev.bundlebadges.sorting.BundleSorting;
import dev.bundlebadges.sorting.CreativeMenuOrder;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.core.component.DataComponents;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.BundleContents;

public final class SortNetworking {
    private static final String INVALID = "bundle_badges.error.sort_invalid";
    private static final SlotRequests REQUESTS = new SlotRequests("bundle_badges.error.sort_unsupported", INVALID);

    private SortNetworking() {
    }

    public static void initialize() {
        PayloadTypeRegistry.serverboundPlay().register(BundleSortRequest.TYPE, BundleSortRequest.STREAM_CODEC);
        PayloadTypeRegistry.clientboundPlay().register(BundleSortResult.TYPE, BundleSortResult.STREAM_CODEC);
        ServerPlayNetworking.registerGlobalReceiver(BundleSortRequest.TYPE, (request, context) ->
                context.server().execute(() -> handle(context.player(), request)));
    }

    private static void handle(ServerPlayer player, BundleSortRequest request) {
        String error = sort(player, request);
        if (!error.isEmpty()) {
            player.containerMenu.broadcastFullState();
        }
        ServerPlayNetworking.send(player, new BundleSortResult(request.requestId(), error));
    }

    private static String sort(ServerPlayer player, BundleSortRequest request) {
        String error = REQUESTS.check(player, request.requestId(), request.containerId(), request.stateId(),
                request.slotId(), request.target());
        if (!error.isEmpty()) {
            return error;
        }
        Slot slot = player.containerMenu.getSlot(request.slotId());
        ItemStack target = slot.getItem();
        if (!BundleStacks.isSingleNonEmptyBundle(target)) {
            return INVALID;
        }
        BundleContents current = target.get(DataComponents.BUNDLE_CONTENTS);
        var order = CreativeMenuOrder.current(player.level().enabledFeatures(), player.registryAccess());
        BundleContents updated = BundleSorting.sortedContents(current, order);
        if (updated.weight().error().isPresent()
                || BundleStacks.totalCount(updated) != BundleStacks.totalCount(current)) {
            return INVALID;
        }
        ItemStack result = target.copy();
        result.set(DataComponents.BUNDLE_CONTENTS, updated);
        if (!slot.mayPlace(result)) {
            return INVALID;
        }
        slot.setByPlayer(result, target);
        SlotRequests.broadcastChanges(player);
        return "";
    }
}
