package dev.bundlebadges.network;

import dev.bundlebadges.badge.BadgeData;
import dev.bundlebadges.badge.BadgeExchange;
import dev.bundlebadges.badge.BadgeTarget;
import dev.bundlebadges.badge.ShulkerBadgeAccess;
import dev.bundlebadges.badge.ShulkerBadgePlacement;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.WeakHashMap;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.BooleanSupplier;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ItemStackTemplate;
//? if >=26.3 {
import net.minecraft.world.item.component.SwingAnimation;
//?}
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.ShulkerBoxBlock;
import net.minecraft.world.level.block.entity.BaseContainerBlockEntity;
import net.minecraft.world.level.block.entity.ShulkerBoxBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

public final class WorldBadgeNetworking {
    private static final String WORLD_INVALID = "bundle_badges.error.world_invalid";
    private static final Map<ServerPlayer, Integer> LAST_REQUEST = new WeakHashMap<>();
    private static final Map<UUID, Boolean> PLACE_ON_LID = new ConcurrentHashMap<>();
    private static final AtomicReference<BooleanSupplier> CLIENT_PREFERS_LID = new AtomicReference<>(() -> false);

    private WorldBadgeNetworking() {
    }

    public static void initialize() {
        PayloadTypeRegistry.serverboundPlay().register(WorldBadgeRequest.TYPE, WorldBadgeRequest.STREAM_CODEC);
        PayloadTypeRegistry.serverboundPlay().register(ShulkerPlacementPreference.TYPE,
                ShulkerPlacementPreference.STREAM_CODEC);
        PayloadTypeRegistry.clientboundPlay().register(WorldBadgeResult.TYPE, WorldBadgeResult.STREAM_CODEC);
        ServerPlayNetworking.registerGlobalReceiver(WorldBadgeRequest.TYPE, (request, context) ->
                context.server().execute(() -> handle(context.player(), request)));
        ServerPlayNetworking.registerGlobalReceiver(ShulkerPlacementPreference.TYPE, (preference, context) ->
                context.server().execute(() -> setLidPlacement(context.player().getUUID(), preference.placeOnLid())));
        ServerPlayConnectionEvents.DISCONNECT.register((handler, server) ->
                PLACE_ON_LID.remove(handler.player.getUUID()));
    }

    public static void setClientLidPlacementSupplier(BooleanSupplier supplier) {
        CLIENT_PREFERS_LID.set(supplier == null ? () -> false : supplier);
    }

    public static boolean prefersLidPlacement(Player player) {
        if (player == null) {
            return false;
        }
        if (player instanceof ServerPlayer serverPlayer) {
            return Boolean.TRUE.equals(PLACE_ON_LID.get(serverPlayer.getUUID()));
        }
        return CLIENT_PREFERS_LID.get().getAsBoolean();
    }

    private static void setLidPlacement(UUID playerId, boolean placeOnLid) {
        if (placeOnLid) {
            PLACE_ON_LID.put(playerId, Boolean.TRUE);
        } else {
            PLACE_ON_LID.remove(playerId);
        }
    }

    private static void handle(ServerPlayer player, WorldBadgeRequest request) {
        String error = edit(player, request);
        if (!error.isEmpty()) {
            player.inventoryMenu.broadcastFullState();
        }
        ServerPlayNetworking.send(player, new WorldBadgeResult(request.requestId(), error));
    }

    private static String edit(ServerPlayer player, WorldBadgeRequest request) {
        Integer previous = LAST_REQUEST.get(player);
        if (request.requestId() < 0 || previous != null && request.requestId() <= previous) {
            return SlotRequests.STALE;
        }
        LAST_REQUEST.put(player, request.requestId());
        if (player.isCreative() || player.isSpectator() || player.isDeadOrDying()) {
            return "bundle_badges.error.unsupported";
        }
        if (player.containerMenu != player.inventoryMenu) {
            return SlotRequests.STALE;
        }
        Inventory inventory = player.getInventory();
        int selectedSlot = inventory.getSelectedSlot();
        if (request.selectedSlot() != selectedSlot) {
            return SlotRequests.STALE;
        }
        ItemStack held = inventory.getSelectedItem();
        if (!SlotRequests.matches(player, request.heldItem(), held)) {
            return SlotRequests.STALE;
        }
        ServerLevel level = player.level();
        BlockPos pos = request.pos();
        if (!level.isLoaded(pos) || !player.isWithinBlockInteractionRange(pos, 1.0)
                || !player.mayInteract(level, pos)) {
            return WORLD_INVALID;
        }
        BlockState state = level.getBlockState(pos);
        if (!BadgeTarget.isVanillaShulkerBlock(state.getBlock())
                || !(level.getBlockEntity(pos) instanceof ShulkerBoxBlockEntity shulker)) {
            return WORLD_INVALID;
        }
        if (!shulker.canOpen(player)) {
            BaseContainerBlockEntity.sendChestLockedNotifications(Vec3.atCenterOf(pos), player, shulker.getDisplayName());
            return "";
        }
        ItemStackTemplate currentTemplate = shulker.components().get(BadgeData.COMPONENT);
        ItemStack currentStack = currentTemplate == null ? ItemStack.EMPTY : currentTemplate.create();
        if (!SlotRequests.matches(player, request.currentBadge(), currentStack)) {
            return SlotRequests.STALE;
        }
        if (request.forceRetrieve()) {
            if (currentTemplate == null) {
                return "";
            }
            List<ItemStack> items = inventory.getNonEquipmentItems();
            var planned = BadgeExchange.planBlockRetrieve(currentTemplate, items, selectedSlot);
            if (planned.isEmpty()) {
                return "bundle_badges.error.no_space";
            }
            commit(player, level, pos, state, shulker, inventory, items, planned.get(), null,
                    SoundEvents.ITEM_FRAME_REMOVE_ITEM);
            return "";
        }
        if (!held.isEmpty()) {
            String rejection = BadgeData.badgeRejectionError(held);
            if (!rejection.isEmpty()) {
                return rejection;
            }
        }
        if (held.isEmpty() && currentTemplate == null) {
            return "";
        }
        Direction shulkerFacing = state.getValue(ShulkerBoxBlock.FACING);
        ShulkerBadgePlacement currentPlacement = ShulkerBadgePlacement.effective(
                shulkerFacing, ((ShulkerBadgeAccess) shulker).bundleBadges$getBadgePlacement());
        ShulkerBadgePlacement nextPlacement = ShulkerBadgePlacement.forClickedFace(
                request.face(), player.getDirection());
        boolean samePlacement = nextPlacement.equals(currentPlacement);
        boolean sameItem = !held.isEmpty() && currentTemplate != null
                && ItemStack.isSameItemSameComponents(currentStack, held);
        if (sameItem && samePlacement && !BadgeExchange.canMergeRetrieve(currentTemplate, held)) {
            return "";
        }
        List<ItemStack> items = inventory.getNonEquipmentItems();
        var planned = BadgeExchange.planForBlock(currentTemplate, held, items, selectedSlot, samePlacement);
        if (planned.isEmpty()) {
            return "bundle_badges.error.no_space";
        }
        BadgeExchange.BlockPlan plan = planned.get();
        SoundEvent sound = plan.badge() == null
                ? SoundEvents.ITEM_FRAME_REMOVE_ITEM
                : (sameItem && !samePlacement ? SoundEvents.ITEM_FRAME_ROTATE_ITEM : SoundEvents.ITEM_FRAME_ADD_ITEM);
        commit(player, level, pos, state, shulker, inventory, items, plan, nextPlacement, sound);
        return "";
    }

    private static void commit(ServerPlayer player, ServerLevel level, BlockPos pos, BlockState state,
                               ShulkerBoxBlockEntity shulker, Inventory inventory, List<ItemStack> items,
                               BadgeExchange.BlockPlan plan, ShulkerBadgePlacement nextPlacement,
                               SoundEvent sound) {
        for (int index = 0; index < items.size(); index++) {
            if (!ItemStack.matches(items.get(index), plan.inventory().get(index))) {
                inventory.setItem(index, plan.inventory().get(index));
            }
        }
        inventory.setChanged();
        ShulkerBadgePlacement.applyBadgeComponent(shulker, plan.badge());
        ((ShulkerBadgeAccess) shulker).bundleBadges$setBadgePlacement(plan.badge() == null ? null : nextPlacement);
        shulker.setChanged();
        level.sendBlockUpdated(pos, state, state, Block.UPDATE_CLIENTS);
        SlotRequests.broadcastChanges(player);
        level.playSound(null, pos, sound, SoundSource.BLOCKS, 1.0f, 1.0f);
        //? if >=26.3 {
        player.swing(InteractionHand.MAIN_HAND, SwingAnimation.DEFAULT, true);
        //?} else {
        /*player.swing(InteractionHand.MAIN_HAND, true);
        *///?}
    }
}
