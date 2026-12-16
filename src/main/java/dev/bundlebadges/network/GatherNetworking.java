package dev.bundlebadges.network;

import dev.bundlebadges.bundle.BundleStacks;
import dev.bundlebadges.compat.ItemInteractionsCompat;
import dev.bundlebadges.gathering.BundleDumping;
import dev.bundlebadges.gathering.BundleGathering;
import dev.bundlebadges.gathering.GatherScope;
import java.util.List;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.core.component.DataComponents;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.BundleContents;

public final class GatherNetworking {
    private static final String INVALID = "bundle_badges.error.gather_invalid";
    private static final String UNSUPPORTED = "bundle_badges.error.gather_unsupported";
    private static final String DUMP_INVALID = "bundle_badges.error.dump_invalid";
    private static final SlotRequests REQUESTS = new SlotRequests(UNSUPPORTED, INVALID);

    private GatherNetworking() {
    }

    public static void initialize() {
        PayloadTypeRegistry.serverboundPlay().register(BundleGatherRequest.TYPE, BundleGatherRequest.STREAM_CODEC);
        PayloadTypeRegistry.serverboundPlay().register(CarriedBundleGatherRequest.TYPE,
                CarriedBundleGatherRequest.STREAM_CODEC);
        PayloadTypeRegistry.serverboundPlay().register(BundleDumpRequest.TYPE, BundleDumpRequest.STREAM_CODEC);
        PayloadTypeRegistry.clientboundPlay().register(BundleGatherResult.TYPE, BundleGatherResult.STREAM_CODEC);
        ServerPlayNetworking.registerGlobalReceiver(BundleGatherRequest.TYPE, (request, context) ->
                context.server().execute(() -> handle(context.player(), request.requestId(),
                        gatherInSlot(context.player(), request))));
        ServerPlayNetworking.registerGlobalReceiver(CarriedBundleGatherRequest.TYPE, (request, context) ->
                context.server().execute(() -> handle(context.player(), request.requestId(),
                        gatherCarried(context.player(), request))));
        ServerPlayNetworking.registerGlobalReceiver(BundleDumpRequest.TYPE, (request, context) ->
                context.server().execute(() -> handle(context.player(), request.requestId(),
                        dump(context.player(), request))));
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
        return gather(player, BundleHolder.of(slot), slot, slot, request.lockedSlots(), request.ignoreDurability());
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
        return gather(player, BundleHolder.carried(player.containerMenu), anchor, null, request.lockedSlots(), request.ignoreDurability());
    }

    /** Gathers from the scope of {@code anchor}, leaving out {@code bundleSlot} when the bundle sits in a slot. */
    private static Reply gather(ServerPlayer player, BundleHolder holder, Slot anchor, Slot bundleSlot,
                                long lockedSlots, boolean ignoreDurability) {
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
        var planned = BundleGathering.plan(current, ItemInteractionsCompat.maxBundleWeight(target), before,
                ignoreDurability);
        if (planned.isEmpty()) {
            return Reply.rejected(INVALID);
        }
        BundleGathering.Plan plan = planned.get();
        if (plan.outcome() == BundleGathering.Outcome.NOTHING_MATCHED) {
            return Reply.rejected("bundle_badges.error.gather_nothing");
        }
        if (plan.outcome() == BundleGathering.Outcome.BUNDLE_FULL) {
            playBundleSound(player, SoundEvents.BUNDLE_INSERT_FAIL);
            return Reply.rejected("");
        }
        int added = BundleStacks.totalCount(plan.contents()) - BundleStacks.totalCount(current);
        if (added <= 0 || added != totalCount(before) - totalCount(plan.remaining())) {
            return Reply.rejected(INVALID);
        }
        String message = plan.outcome() == BundleGathering.Outcome.FILLED ? "bundle_badges.message.gather_partial" : "";
        return apply(player, holder, plan.contents(), sourceSlots, before, plan.remaining(), SoundEvents.BUNDLE_INSERT,
                message, INVALID);
    }

    private static Reply dump(ServerPlayer player, BundleDumpRequest request) {
        String error = request.carried()
                ? REQUESTS.checkCarried(player, request.requestId(), request.containerId(), request.stateId(),
                        request.bundle())
                : REQUESTS.check(player, request.requestId(), request.containerId(), request.stateId(),
                        request.slotId(), request.bundle());
        if (!error.isEmpty()) {
            return Reply.rejected(switch (error) {
                case INVALID -> DUMP_INVALID;
                case UNSUPPORTED -> "bundle_badges.error.dump_unsupported";
                default -> error;
            });
        }
        Slot anchor = SlotRequests.realSlot(player, request.slotId());
        if (anchor == null) {
            return Reply.rejected(DUMP_INVALID);
        }
        AbstractContainerMenu menu = player.containerMenu;
        BundleHolder holder = request.carried() ? BundleHolder.carried(menu) : BundleHolder.of(anchor);
        if (!BundleStacks.isSingleNonEmptyBundle(holder.stack())) {
            return Reply.rejected(DUMP_INVALID);
        }
        var destinations = GatherScope.destinations(menu, anchor, player, request.lockedSlots(),
                request.carried() ? null : anchor);
        if (destinations.isEmpty()) {
            return Reply.rejected(DUMP_INVALID);
        }
        List<Slot> slots = destinations.get();
        List<BundleDumping.Destination> targets = slots.stream().map(slot -> new BundleDumping.Destination(
                slot.getItem(), item -> slot.mayPlace(item) ? slot.getMaxStackSize(item) : 0)).toList();
        BundleContents current = holder.stack().get(DataComponents.BUNDLE_CONTENTS);
        BundleDumping.Plan plan = BundleDumping.plan(current, targets, request.ignoreDurability());
        return switch (plan.outcome()) {
            case NOTHING_MATCHED -> Reply.rejected("bundle_badges.error.dump_nothing");
            case NO_SPACE -> Reply.rejected("bundle_badges.error.dump_no_space");
            case PARTIAL, DUMPED -> {
                List<ItemStack> before = targets.stream().map(BundleDumping.Destination::item).toList();
                int removed = BundleStacks.totalCount(current) - BundleStacks.totalCount(plan.contents());
                if (removed <= 0 || removed != totalCount(plan.destinationItems()) - totalCount(before)) {
                    yield Reply.rejected(DUMP_INVALID);
                }
                String message = plan.outcome() == BundleDumping.Outcome.PARTIAL
                        ? "bundle_badges.message.dump_partial" : "";
                yield apply(player, holder, plan.contents(), slots, before, plan.destinationItems(),
                        SoundEvents.BUNDLE_REMOVE_ONE, message, DUMP_INVALID);
            }
        };
    }

    private static Reply apply(ServerPlayer player, BundleHolder holder, BundleContents contents, List<Slot> slots,
                               List<ItemStack> before, List<ItemStack> after, SoundEvent sound, String message,
                               String invalid) {
        ItemStack result = holder.stack().copy();
        result.set(DataComponents.BUNDLE_CONTENTS, contents);
        if (!holder.accepts().test(result)) {
            return Reply.rejected(invalid);
        }
        for (int index = 0; index < slots.size(); index++) {
            if (!ItemStack.matches(before.get(index), after.get(index))) {
                slots.get(index).setByPlayer(after.get(index), before.get(index));
            }
        }
        holder.replace().accept(result);
        SlotRequests.broadcastChanges(player);
        playBundleSound(player, sound);
        return new Reply(message, true);
    }

    private static void playBundleSound(ServerPlayer player, SoundEvent sound) {
        player.level().playSound(null, player.getX(), player.getY(), player.getZ(), sound,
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
