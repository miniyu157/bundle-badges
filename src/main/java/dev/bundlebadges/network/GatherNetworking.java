package dev.bundlebadges.network;

import dev.bundlebadges.bundle.BundleStacks;
import dev.bundlebadges.compat.ItemInteractionsCompat;
import dev.bundlebadges.gathering.BundleDumping;
import dev.bundlebadges.gathering.BundleGathering;
import dev.bundlebadges.gathering.GatherScope;
import dev.bundlebadges.gathering.PortableTransfer;
import java.util.ArrayList;
import java.util.List;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.core.component.DataComponents;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.Container;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ItemStackTemplate;
import net.minecraft.world.item.component.BundleContents;
import net.minecraft.world.item.component.ItemContainerContents;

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
        PayloadTypeRegistry.serverboundPlay().register(StorageTransferRequest.TYPE,
                StorageTransferRequest.STREAM_CODEC);
        PayloadTypeRegistry.serverboundPlay().register(PortableTransferRequest.TYPE,
                PortableTransferRequest.STREAM_CODEC);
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
        ServerPlayNetworking.registerGlobalReceiver(StorageTransferRequest.TYPE, (request, context) ->
                context.server().execute(() -> handle(context.player(), request.requestId(),
                        transferStorage(context.player(), request))));
        ServerPlayNetworking.registerGlobalReceiver(PortableTransferRequest.TYPE, (request, context) ->
                context.server().execute(() -> handle(context.player(), request.requestId(),
                        transferPortable(context.player(), request))));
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

    private static Reply transferStorage(ServerPlayer player, StorageTransferRequest request) {
        String invalid = request.dump() ? DUMP_INVALID : INVALID;
        String error = request.carried()
                ? REQUESTS.checkCarried(player, request.requestId(), request.containerId(), request.stateId(),
                        request.target())
                : REQUESTS.check(player, request.requestId(), request.containerId(), request.stateId(),
                        request.slotId(), request.target());
        if (!error.isEmpty()) {
            return Reply.rejected(switch (error) {
                case INVALID -> invalid;
                case UNSUPPORTED -> request.dump() ? "bundle_badges.error.dump_unsupported" : UNSUPPORTED;
                default -> error;
            });
        }
        Slot anchor = SlotRequests.realSlot(player, request.slotId());
        if (anchor == null) {
            return Reply.rejected(invalid);
        }
        AbstractContainerMenu menu = player.containerMenu;
        BundleHolder holder = request.carried() ? BundleHolder.carried(menu) : BundleHolder.of(anchor);
        var storage = ItemInteractionsCompat.storage(holder.stack(), player).orElse(null);
        if (storage == null) {
            return Reply.rejected(invalid);
        }
        if (storage.kind() == ItemInteractionsCompat.StorageKind.ENDER_CHEST
                && anchor.container == player.getEnderChestInventory()) {
            return Reply.rejected(invalid);
        }
        Slot storageSlot = request.carried() ? null : anchor;
        return request.dump()
                ? dumpStorage(player, holder, storage, anchor, storageSlot, request.lockedSlots(),
                        request.ignoreDurability())
                : gatherStorage(player, holder, storage, anchor, storageSlot, request.lockedSlots(),
                        request.ignoreDurability());
    }

    private static Reply gatherStorage(ServerPlayer player, BundleHolder holder, ItemInteractionsCompat.StorageInfo storage,
                                       Slot anchor, Slot storageSlot, long lockedSlots, boolean ignoreDurability) {
        ItemStack target = holder.stack();
        AbstractContainerMenu menu = player.containerMenu;
        var sources = GatherScope.sources(menu, anchor, player, lockedSlots);
        if (sources.isEmpty()) {
            return Reply.rejected(INVALID);
        }
        List<Slot> sourceSlots = sources.get().stream().filter(slot -> slot != storageSlot).toList();
        List<ItemStack> before = sourceSlots.stream().map(Slot::getItem).toList();
        return switch (storage.kind()) {
            case CONTAINER -> {
                ItemContainerContents current = target.get(DataComponents.CONTAINER);
                var planned = BundleGathering.planContainer(current, storage.capacity(), storage.mayPlace(), before,
                        ignoreDurability);
                if (planned.isEmpty()) {
                    yield Reply.rejected(INVALID);
                }
                BundleGathering.ContainerPlan plan = planned.get();
                if (plan.outcome() == BundleGathering.Outcome.NOTHING_MATCHED) {
                    yield Reply.rejected("bundle_badges.error.gather_nothing");
                }
                if (plan.outcome() == BundleGathering.Outcome.BUNDLE_FULL) {
                    ItemInteractionsCompat.clearSelectedItem(target, player);
                    playBundleSound(player, SoundEvents.BUNDLE_INSERT_FAIL);
                    yield Reply.rejected("");
                }
                int added = totalCount(plan.contents()) - totalCount(current);
                if (added <= 0 || added != totalCount(before) - totalCount(plan.remaining())) {
                    yield Reply.rejected(INVALID);
                }
                String message = plan.outcome() == BundleGathering.Outcome.FILLED
                        ? "bundle_badges.message.gather_partial" : "";
                yield applyContainer(player, holder, plan.contents(), sourceSlots, before, plan.remaining(),
                        SoundEvents.BUNDLE_INSERT, message, INVALID);
            }
            case ENDER_CHEST -> {
                Container enderChest = player.getEnderChestInventory();
                List<ItemStack> beforeStorage = snapshot(enderChest);
                var planned = BundleGathering.planSlots(beforeStorage, enderChest.getMaxStackSize(),
                        storage.mayPlace(), before, ignoreDurability);
                if (planned.isEmpty()) {
                    yield Reply.rejected(INVALID);
                }
                BundleGathering.SlotsPlan plan = planned.get();
                if (plan.outcome() == BundleGathering.Outcome.NOTHING_MATCHED) {
                    yield Reply.rejected("bundle_badges.error.gather_nothing");
                }
                if (plan.outcome() == BundleGathering.Outcome.BUNDLE_FULL) {
                    ItemInteractionsCompat.clearSelectedItem(target, player);
                    playBundleSound(player, SoundEvents.BUNDLE_INSERT_FAIL);
                    yield Reply.rejected("");
                }
                if (plan.slots().size() != enderChest.getContainerSize()) {
                    yield Reply.rejected(INVALID);
                }
                int added = totalCount(plan.slots()) - totalCount(beforeStorage);
                if (added <= 0 || added != totalCount(before) - totalCount(plan.remaining())) {
                    yield Reply.rejected(INVALID);
                }
                String message = plan.outcome() == BundleGathering.Outcome.FILLED
                        ? "bundle_badges.message.gather_partial" : "";
                yield applyEnderChest(player, target, enderChest, plan.slots(), sourceSlots, before, plan.remaining(),
                        SoundEvents.BUNDLE_INSERT, message);
            }
        };
    }

    private static Reply dumpStorage(ServerPlayer player, BundleHolder holder, ItemInteractionsCompat.StorageInfo storage,
                                     Slot anchor, Slot storageSlot, long lockedSlots, boolean ignoreDurability) {
        ItemStack target = holder.stack();
        AbstractContainerMenu menu = player.containerMenu;
        var destinations = GatherScope.destinations(menu, anchor, player, lockedSlots, storageSlot);
        if (destinations.isEmpty()) {
            return Reply.rejected(DUMP_INVALID);
        }
        List<Slot> slots = destinations.get();
        List<BundleDumping.Destination> targets = slots.stream().map(slot -> new BundleDumping.Destination(
                slot.getItem(), item -> slot.mayPlace(item) ? slot.getMaxStackSize(item) : 0)).toList();
        List<ItemStack> before = targets.stream().map(BundleDumping.Destination::item).toList();
        return switch (storage.kind()) {
            case CONTAINER -> {
                ItemContainerContents current = target.get(DataComponents.CONTAINER);
                var planned = BundleDumping.planContainer(current, storage.capacity(), targets, ignoreDurability);
                if (planned.isEmpty()) {
                    yield Reply.rejected(DUMP_INVALID);
                }
                BundleDumping.ContainerPlan plan = planned.get();
                yield switch (plan.outcome()) {
                    case NOTHING_MATCHED -> Reply.rejected("bundle_badges.error.dump_nothing");
                    case NO_SPACE -> Reply.rejected("bundle_badges.error.dump_no_space");
                    case PARTIAL, DUMPED -> {
                        int removed = totalCount(current) - totalCount(plan.contents());
                        if (removed <= 0 || removed != totalCount(plan.destinationItems()) - totalCount(before)) {
                            yield Reply.rejected(DUMP_INVALID);
                        }
                        String message = plan.outcome() == BundleDumping.Outcome.PARTIAL
                                ? "bundle_badges.message.dump_partial" : "";
                        yield applyContainer(player, holder, plan.contents(), slots, before, plan.destinationItems(),
                                SoundEvents.BUNDLE_REMOVE_ONE, message, DUMP_INVALID);
                    }
                };
            }
            case ENDER_CHEST -> {
                Container enderChest = player.getEnderChestInventory();
                List<ItemStack> beforeStorage = snapshot(enderChest);
                BundleDumping.SlotsPlan plan = BundleDumping.planSlots(beforeStorage, targets, ignoreDurability);
                yield switch (plan.outcome()) {
                    case NOTHING_MATCHED -> Reply.rejected("bundle_badges.error.dump_nothing");
                    case NO_SPACE -> Reply.rejected("bundle_badges.error.dump_no_space");
                    case PARTIAL, DUMPED -> {
                        if (plan.slots().size() != enderChest.getContainerSize()) {
                            yield Reply.rejected(DUMP_INVALID);
                        }
                        int removed = totalCount(beforeStorage) - totalCount(plan.slots());
                        if (removed <= 0 || removed != totalCount(plan.destinationItems()) - totalCount(before)) {
                            yield Reply.rejected(DUMP_INVALID);
                        }
                        String message = plan.outcome() == BundleDumping.Outcome.PARTIAL
                                ? "bundle_badges.message.dump_partial" : "";
                        yield applyEnderChest(player, target, enderChest, plan.slots(), slots, before,
                                plan.destinationItems(), SoundEvents.BUNDLE_REMOVE_ONE, message);
                    }
                };
            }
        };
    }

    private static Reply applyContainer(ServerPlayer player, BundleHolder holder, ItemContainerContents contents,
                                        List<Slot> slots, List<ItemStack> before, List<ItemStack> after,
                                        SoundEvent sound, String message, String invalid) {
        ItemStack result = holder.stack().copy();
        result.set(DataComponents.CONTAINER, contents);
        if (!holder.accepts().test(result)) {
            return Reply.rejected(invalid);
        }
        updateSlots(slots, before, after);
        holder.replace().accept(result);
        ItemInteractionsCompat.clearSelectedItem(result, player);
        SlotRequests.broadcastChanges(player);
        playBundleSound(player, sound);
        return new Reply(message, true);
    }

    private static Reply applyEnderChest(ServerPlayer player, ItemStack target, Container enderChest,
                                         List<ItemStack> updatedStorage, List<Slot> slots, List<ItemStack> before,
                                         List<ItemStack> after, SoundEvent sound, String message) {
        updateSlots(slots, before, after);
        for (int index = 0; index < updatedStorage.size(); index++) {
            enderChest.setItem(index, updatedStorage.get(index));
        }
        enderChest.setChanged();
        ItemInteractionsCompat.clearSelectedItem(target, player);
        ItemInteractionsCompat.broadcastChanges(target, player);
        SlotRequests.broadcastChanges(player);
        playBundleSound(player, sound);
        return new Reply(message, true);
    }

    private static void updateSlots(List<Slot> slots, List<ItemStack> before, List<ItemStack> after) {
        for (int index = 0; index < slots.size(); index++) {
            if (!ItemStack.matches(before.get(index), after.get(index))) {
                slots.get(index).setByPlayer(after.get(index), before.get(index));
            }
        }
    }

    private static List<ItemStack> snapshot(Container container) {
        List<ItemStack> items = new ArrayList<>(container.getContainerSize());
        for (int index = 0; index < container.getContainerSize(); index++) {
            items.add(container.getItem(index).copy());
        }
        return items;
    }

    private static int totalCount(ItemContainerContents contents) {
        int total = 0;
        for (ItemStackTemplate template : contents.nonEmptyItems()) {
            total += template.count();
        }
        return total;
    }

    private static Reply transferPortable(ServerPlayer player, PortableTransferRequest request) {
        String invalid = request.dump() ? DUMP_INVALID : INVALID;
        String error = REQUESTS.checkCarriedAndSlot(player, request.requestId(), request.containerId(),
                request.stateId(), request.slotId(), request.carried(), request.target());
        if (!error.isEmpty()) {
            return Reply.rejected(switch (error) {
                case INVALID -> invalid;
                case UNSUPPORTED -> request.dump() ? "bundle_badges.error.dump_unsupported" : UNSUPPORTED;
                default -> error;
            });
        }
        AbstractContainerMenu menu = player.containerMenu;
        Slot anchor = SlotRequests.realSlot(player, request.slotId());
        if (anchor == null || !GatherScope.supports(menu, anchor, player)) {
            return Reply.rejected(invalid);
        }
        ItemStack carriedStack = menu.getCarried();
        ItemStack hoveredStack = anchor.getItem();
        Endpoint carried = classifyEndpoint(carriedStack, player);
        Endpoint hovered = classifyEndpoint(hoveredStack, player);
        if (carried == null || hovered == null) {
            return Reply.rejected(invalid);
        }
        if (carried.isEnderChest() && hovered.isEnderChest()) {
            return Reply.rejected(invalid);
        }
        if ((carried.isEnderChest() || hovered.isEnderChest()) && anchor.container == player.getEnderChestInventory()) {
            return Reply.rejected(invalid);
        }
        Endpoint source = request.dump() ? carried : hovered;
        Endpoint receiver = request.dump() ? hovered : carried;
        boolean partialFirst = !request.dump();
        Container enderChest = player.getEnderChestInventory();
        List<ItemStack> sourceSlots = readEndpoint(source, enderChest);
        if (sourceSlots == null) {
            return Reply.rejected(invalid);
        }
        int beforeSourceCount = totalCount(sourceSlots);
        PortableTransfer.Outcome outcome;
        List<ItemStack> afterSourceSlots;
        int beforeReceiverCount;
        int afterReceiverCount;
        BundleContents updatedReceiverBundle = null;
        List<ItemStack> updatedReceiverSlots = null;
        if (receiver.isBundle()) {
            BundleContents currentReceiver = receiver.stack().get(DataComponents.BUNDLE_CONTENTS);
            var readReceiver = PortableTransfer.readBundle(currentReceiver);
            if (readReceiver.isEmpty()) {
                return Reply.rejected(invalid);
            }
            beforeReceiverCount = totalCount(readReceiver.get());
            var planned = PortableTransfer.planIntoBundle(sourceSlots, currentReceiver,
                    ItemInteractionsCompat.maxBundleWeight(receiver.stack()), request.ignoreDurability(), partialFirst);
            if (planned.isEmpty()) {
                return Reply.rejected(invalid);
            }
            outcome = planned.get().outcome();
            afterSourceSlots = planned.get().sourceSlots();
            updatedReceiverBundle = planned.get().receiver();
            afterReceiverCount = BundleStacks.totalCount(updatedReceiverBundle);
        } else {
            List<ItemStack> currentReceiverSlots = readEndpoint(receiver, enderChest);
            if (currentReceiverSlots == null) {
                return Reply.rejected(invalid);
            }
            beforeReceiverCount = totalCount(currentReceiverSlots);
            int maxStack = receiver.isEnderChest() ? enderChest.getMaxStackSize() : Integer.MAX_VALUE;
            var planned = PortableTransfer.planIntoSlots(sourceSlots, currentReceiverSlots, maxStack,
                    receiver.storage().mayPlace(), request.ignoreDurability(), partialFirst);
            if (planned.isEmpty()) {
                return Reply.rejected(invalid);
            }
            outcome = planned.get().outcome();
            afterSourceSlots = planned.get().sourceSlots();
            updatedReceiverSlots = planned.get().receiverSlots();
            if (updatedReceiverSlots.size() != currentReceiverSlots.size()) {
                return Reply.rejected(invalid);
            }
            afterReceiverCount = totalCount(updatedReceiverSlots);
        }
        ItemStack storageForSelection = carried.isStorage() ? carriedStack
                : hovered.isStorage() ? hoveredStack : null;
        if (outcome == PortableTransfer.Outcome.NOTHING_MATCHED) {
            return Reply.rejected(request.dump() ? "bundle_badges.error.dump_nothing" : "bundle_badges.error.gather_nothing");
        }
        if (outcome == PortableTransfer.Outcome.NO_SPACE) {
            if (request.dump()) {
                return Reply.rejected("bundle_badges.error.dump_no_space");
            }
            if (storageForSelection != null) {
                ItemInteractionsCompat.clearSelectedItem(storageForSelection, player);
            }
            playBundleSound(player, SoundEvents.BUNDLE_INSERT_FAIL);
            return Reply.rejected("");
        }
        int movedFromSource = beforeSourceCount - totalCount(afterSourceSlots);
        int addedToReceiver = afterReceiverCount - beforeReceiverCount;
        if (movedFromSource <= 0 || movedFromSource != addedToReceiver
                || beforeSourceCount + beforeReceiverCount != totalCount(afterSourceSlots) + afterReceiverCount) {
            return Reply.rejected(invalid);
        }
        ItemStack newSourceStack = source.isEnderChest() ? null : materializeEndpoint(source, afterSourceSlots);
        ItemStack newReceiverStack = receiver.isEnderChest() ? null
                : receiver.isBundle()
                        ? withBundleContents(receiver.stack(), updatedReceiverBundle)
                        : withContainerContents(receiver.stack(), PortableTransfer.toContainerContents(updatedReceiverSlots));
        if (!source.isEnderChest() && newSourceStack == null || !receiver.isEnderChest() && newReceiverStack == null) {
            return Reply.rejected(invalid);
        }
        ItemStack updatedCarried = request.dump() ? newSourceStack : newReceiverStack;
        ItemStack updatedHovered = request.dump() ? newReceiverStack : newSourceStack;
        if (!hovered.isEnderChest() && !anchor.mayPlace(updatedHovered)) {
            return Reply.rejected(invalid);
        }
        if (!carried.isEnderChest()) {
            menu.setCarried(updatedCarried);
        }
        if (!hovered.isEnderChest()) {
            anchor.setByPlayer(updatedHovered, hoveredStack);
        }
        List<ItemStack> newEnderChestSlots = source.isEnderChest() ? afterSourceSlots
                : receiver.isEnderChest() ? updatedReceiverSlots : null;
        if (newEnderChestSlots != null) {
            for (int index = 0; index < newEnderChestSlots.size(); index++) {
                enderChest.setItem(index, newEnderChestSlots.get(index));
            }
            enderChest.setChanged();
            ItemStack enderChestStack = carried.isEnderChest() ? carriedStack : hoveredStack;
            ItemInteractionsCompat.broadcastChanges(enderChestStack, player);
        }
        if (storageForSelection != null) {
            ItemInteractionsCompat.clearSelectedItem(storageForSelection, player);
        }
        SlotRequests.broadcastChanges(player);
        playBundleSound(player, request.dump() ? SoundEvents.BUNDLE_REMOVE_ONE : SoundEvents.BUNDLE_INSERT);
        String message = outcome == PortableTransfer.Outcome.PARTIAL
                ? (request.dump() ? "bundle_badges.message.dump_partial" : "bundle_badges.message.gather_partial")
                : "";
        return new Reply(message, true);
    }

    private static Endpoint classifyEndpoint(ItemStack stack, ServerPlayer player) {
        if (BundleStacks.isSingleNonEmptyBundle(stack)) {
            return new Endpoint(stack, null);
        }
        var storage = ItemInteractionsCompat.storage(stack, player);
        return storage.map(info -> new Endpoint(stack, info)).orElse(null);
    }

    private static List<ItemStack> readEndpoint(Endpoint endpoint, Container enderChest) {
        if (endpoint.isBundle()) {
            return PortableTransfer.readBundle(endpoint.stack().get(DataComponents.BUNDLE_CONTENTS)).orElse(null);
        }
        if (endpoint.isEnderChest()) {
            return snapshot(enderChest);
        }
        return PortableTransfer.readContainer(endpoint.stack().get(DataComponents.CONTAINER),
                endpoint.storage().capacity()).orElse(null);
    }

    private static ItemStack materializeEndpoint(Endpoint endpoint, List<ItemStack> slots) {
        if (endpoint.isBundle()) {
            var contents = PortableTransfer.toBundleContents(slots);
            return contents.map(value -> withBundleContents(endpoint.stack(), value)).orElse(null);
        }
        return withContainerContents(endpoint.stack(), PortableTransfer.toContainerContents(slots));
    }

    private static ItemStack withBundleContents(ItemStack stack, BundleContents contents) {
        ItemStack copy = stack.copy();
        copy.set(DataComponents.BUNDLE_CONTENTS, contents);
        return copy;
    }

    private static ItemStack withContainerContents(ItemStack stack, ItemContainerContents contents) {
        ItemStack copy = stack.copy();
        copy.set(DataComponents.CONTAINER, contents);
        return copy;
    }

    private record Endpoint(ItemStack stack, ItemInteractionsCompat.StorageInfo storage) {
        private boolean isBundle() {
            return storage == null;
        }

        private boolean isStorage() {
            return storage != null;
        }

        private boolean isEnderChest() {
            return storage != null && storage.kind() == ItemInteractionsCompat.StorageKind.ENDER_CHEST;
        }
    }

    private static Reply apply(ServerPlayer player, BundleHolder holder, BundleContents contents, List<Slot> slots,
                               List<ItemStack> before, List<ItemStack> after, SoundEvent sound, String message,
                               String invalid) {
        ItemStack result = holder.stack().copy();
        result.set(DataComponents.BUNDLE_CONTENTS, contents);
        if (!holder.accepts().test(result)) {
            return Reply.rejected(invalid);
        }
        updateSlots(slots, before, after);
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
