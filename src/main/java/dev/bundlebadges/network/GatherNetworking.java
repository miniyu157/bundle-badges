package dev.bundlebadges.network;

import dev.bundlebadges.bundle.BundleStacks;
import dev.bundlebadges.compat.ItemInteractionsCompat;
import dev.bundlebadges.gathering.BundleGathering;
import dev.bundlebadges.gathering.GatherScope;
import java.util.List;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.core.component.DataComponents;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.BundleContents;

public final class GatherNetworking {
    private static final String INVALID = "bundle_badges.error.gather_invalid";
    private static final SlotRequests REQUESTS = new SlotRequests("bundle_badges.error.gather_unsupported", INVALID);

    private GatherNetworking() {
    }

    public static void initialize() {
        PayloadTypeRegistry.serverboundPlay().register(BundleGatherRequest.TYPE, BundleGatherRequest.STREAM_CODEC);
        PayloadTypeRegistry.clientboundPlay().register(BundleGatherResult.TYPE, BundleGatherResult.STREAM_CODEC);
        ServerPlayNetworking.registerGlobalReceiver(BundleGatherRequest.TYPE, (request, context) ->
                context.server().execute(() -> handle(context.player(), request)));
    }

    private static void handle(ServerPlayer player, BundleGatherRequest request) {
        String error = gather(player, request);
        if (!error.isEmpty()) {
            player.containerMenu.broadcastFullState();
        }
        ServerPlayNetworking.send(player, new BundleGatherResult(request.requestId(), error));
    }

    private static String gather(ServerPlayer player, BundleGatherRequest request) {
        String error = REQUESTS.check(player, request.requestId(), request.containerId(), request.stateId(),
                request.slotId(), request.target());
        if (!error.isEmpty()) {
            return error;
        }
        AbstractContainerMenu menu = player.containerMenu;
        Slot slot = menu.getSlot(request.slotId());
        ItemStack target = slot.getItem();
        if (!BundleStacks.isSingleNonEmptyBundle(target)) {
            return INVALID;
        }
        var sources = GatherScope.sources(menu, slot, player);
        if (sources.isEmpty()) {
            return INVALID;
        }
        List<Slot> sourceSlots = sources.get();
        List<ItemStack> before = sourceSlots.stream().map(Slot::getItem).toList();
        BundleContents current = target.get(DataComponents.BUNDLE_CONTENTS);
        var planned = BundleGathering.plan(current, ItemInteractionsCompat.maxBundleWeight(target), before);
        if (planned.isEmpty()) {
            return INVALID;
        }
        BundleGathering.Plan plan = planned.get();
        if (plan.outcome() == BundleGathering.Outcome.NOTHING_MATCHED) {
            return "bundle_badges.error.gather_nothing";
        }
        if (plan.outcome() == BundleGathering.Outcome.BUNDLE_FULL) {
            return "bundle_badges.error.gather_full";
        }
        int added = BundleStacks.totalCount(plan.contents()) - BundleStacks.totalCount(current);
        if (added <= 0 || added != totalCount(before) - totalCount(plan.remaining())) {
            return INVALID;
        }
        ItemStack result = target.copy();
        result.set(DataComponents.BUNDLE_CONTENTS, plan.contents());
        if (!slot.mayPlace(result)) {
            return INVALID;
        }
        for (int index = 0; index < sourceSlots.size(); index++) {
            ItemStack remaining = plan.remaining().get(index);
            if (!ItemStack.matches(before.get(index), remaining)) {
                sourceSlots.get(index).setByPlayer(remaining, before.get(index));
            }
        }
        slot.setByPlayer(result, target);
        SlotRequests.broadcastChanges(player);
        return "";
    }

    private static int totalCount(List<ItemStack> stacks) {
        return stacks.stream().mapToInt(ItemStack::getCount).sum();
    }
}
