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
import net.minecraft.sounds.SoundEvents;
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
        PayloadTypeRegistry.serverboundPlay().register(CarriedBundleGatherRequest.TYPE,
                CarriedBundleGatherRequest.STREAM_CODEC);
        PayloadTypeRegistry.clientboundPlay().register(BundleGatherResult.TYPE, BundleGatherResult.STREAM_CODEC);
        ServerPlayNetworking.registerGlobalReceiver(BundleGatherRequest.TYPE, (request, context) ->
                context.server().execute(() -> handle(context.player(), request.requestId(),
                        gatherInSlot(context.player(), request))));
        ServerPlayNetworking.registerGlobalReceiver(CarriedBundleGatherRequest.TYPE, (request, context) ->
                context.server().execute(() -> handle(context.player(), request.requestId(),
                        gatherCarried(context.player(), request))));
    }

    private static void handle(ServerPlayer player, int requestId, Reply reply) {
        if (!reply.applied()) {
            player.containerMenu.broadcastFullState();
        }
        ServerPlayNetworking.send(player, new BundleGatherResult(requestId, reply.message()));
    }

    private static Reply gatherInSlot(ServerPlayer player, BundleGatherRequest request) {
        String error = REQUESTS.check(player, request.requestId(), request.containerId(), request.stateId(),
                request.slotId(), request.target());
        if (!error.isEmpty()) {
            return Reply.rejected(error);
        }
        Slot slot = player.containerMenu.getSlot(request.slotId());
        return gather(player, BundleHolder.of(slot), slot, slot, request.lockedSlots());
    }

    private static Reply gatherCarried(ServerPlayer player, CarriedBundleGatherRequest request) {
        String error = REQUESTS.checkCarried(player, request.requestId(), request.containerId(), request.stateId(),
                request.carried());
        if (!error.isEmpty()) {
            return Reply.rejected(error);
        }
        Slot anchor = SlotRequests.realSlot(player, request.slotId());
        if (anchor == null) {
            return Reply.rejected(INVALID);
        }
        return gather(player, BundleHolder.carried(player.containerMenu), anchor, null, request.lockedSlots());
    }

    /** Gathers from the scope of {@code anchor}, leaving out {@code bundleSlot} when the bundle sits in a slot. */
    private static Reply gather(ServerPlayer player, BundleHolder holder, Slot anchor, Slot bundleSlot,
                                long lockedSlots) {
        ItemStack target = holder.stack();
        if (!BundleStacks.isSingleNonEmptyBundle(target)) {
            return Reply.rejected(INVALID);
        }
        AbstractContainerMenu menu = player.containerMenu;
        var sources = GatherScope.sources(menu, anchor, player, lockedSlots);
        if (sources.isEmpty()) {
            return Reply.rejected(INVALID);
        }
        List<Slot> sourceSlots = sources.get().stream().filter(slot -> slot != bundleSlot).toList();
        List<ItemStack> before = sourceSlots.stream().map(Slot::getItem).toList();
        BundleContents current = target.get(DataComponents.BUNDLE_CONTENTS);
        var planned = BundleGathering.plan(current, ItemInteractionsCompat.maxBundleWeight(target), before);
        if (planned.isEmpty()) {
            return Reply.rejected(INVALID);
        }
        BundleGathering.Plan plan = planned.get();
        if (plan.outcome() == BundleGathering.Outcome.NOTHING_MATCHED) {
            return Reply.rejected("bundle_badges.error.gather_nothing");
        }
        if (plan.outcome() == BundleGathering.Outcome.BUNDLE_FULL) {
            return Reply.rejected("bundle_badges.error.gather_full");
        }
        int added = BundleStacks.totalCount(plan.contents()) - BundleStacks.totalCount(current);
        if (added <= 0 || added != totalCount(before) - totalCount(plan.remaining())) {
            return Reply.rejected(INVALID);
        }
        ItemStack result = target.copy();
        result.set(DataComponents.BUNDLE_CONTENTS, plan.contents());
        if (!holder.accepts().test(result)) {
            return Reply.rejected(INVALID);
        }
        for (int index = 0; index < sourceSlots.size(); index++) {
            ItemStack remaining = plan.remaining().get(index);
            if (!ItemStack.matches(before.get(index), remaining)) {
                sourceSlots.get(index).setByPlayer(remaining, before.get(index));
            }
        }
        holder.replace().accept(result);
        SlotRequests.broadcastChanges(player);
        playInsertSound(player);
        return new Reply(plan.outcome() == BundleGathering.Outcome.FILLED ? "bundle_badges.message.gather_partial" : "",
                true);
    }

    // Vanilla's bundle insert sound. Unlike Player.playSound, this includes the player, whose client plays nothing.
    private static void playInsertSound(ServerPlayer player) {
        player.level().playSound(null, player.getX(), player.getY(), player.getZ(), SoundEvents.BUNDLE_INSERT,
                player.getSoundSource(), 0.8F, 0.8F + player.getRandom().nextFloat() * 0.4F);
    }

    private static int totalCount(List<ItemStack> stacks) {
        return stacks.stream().mapToInt(ItemStack::getCount).sum();
    }

    /** A translation key to show the player, if any, and whether the request changed the menu. */
    private record Reply(String message, boolean applied) {
        private static Reply rejected(String error) {
            return new Reply(error, false);
        }
    }
}
