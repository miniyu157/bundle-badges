package dev.bundlebadges.client;

import dev.bundlebadges.badge.BadgeData;
import dev.bundlebadges.badge.BadgeTarget;
import dev.bundlebadges.client.config.ClientConfig;
import dev.bundlebadges.network.ShulkerPlacementPreference;
import dev.bundlebadges.network.WorldBadgeNetworking;
import dev.bundlebadges.network.WorldBadgeRequest;
import dev.bundlebadges.network.WorldBadgeResult;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.network.HashedStack;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ItemStackTemplate;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.ShulkerBoxBlockEntity;
import net.minecraft.world.phys.BlockHitResult;

public final class WorldBadgeInput {
    private static final long TIMEOUT_NANOS = 10_000_000_000L;

    private static int pendingRequestId = -1;
    private static int nextRequestId;
    private static long pendingSentAt;
    private static boolean awaitingUseRelease;

    private WorldBadgeInput() {
    }

    public static void initialize() {
        WorldBadgeNetworking.setClientLidPlacementSupplier(
                () -> ClientConfig.shulkerBadgeOnLid()
                        && ClientPlayNetworking.canSend(ShulkerPlacementPreference.TYPE));
        ClientPlayConnectionEvents.JOIN.register((handler, sender, client) -> {
            if (ClientPlayNetworking.canSend(ShulkerPlacementPreference.TYPE)) {
                sender.sendPacket(new ShulkerPlacementPreference(ClientConfig.shulkerBadgeOnLid()));
            }
        });
        ClientPlayNetworking.registerGlobalReceiver(WorldBadgeResult.TYPE, (result, context) ->
                context.client().execute(() -> complete(context.client(), result)));
        ClientTickEvents.END_CLIENT_TICK.register(WorldBadgeInput::tick);
    }

    public static void syncPlacementPreference() {
        Minecraft client = Minecraft.getInstance();
        if (client != null && client.getConnection() != null
                && ClientPlayNetworking.canSend(ShulkerPlacementPreference.TYPE)) {
            ClientPlayNetworking.send(new ShulkerPlacementPreference(ClientConfig.shulkerBadgeOnLid()));
        }
    }

    public static InteractionResult onUseItemOn(LocalPlayer player, InteractionHand hand, BlockHitResult hitResult) {
        if (!ClientConfig.worldShulkerBadgesEnabled() || hand != InteractionHand.MAIN_HAND
                || !BadgeInput.isModifierDown()) {
            return null;
        }
        Minecraft client = Minecraft.getInstance();
        Level level = client.level;
        if (level == null || client.gui.screen() != null || client.getConnection() == null || player != client.player) {
            return null;
        }
        BlockPos pos = hitResult.getBlockPos();
        if (!BadgeTarget.isVanillaShulkerBlock(level.getBlockState(pos).getBlock())
                || !(level.getBlockEntity(pos) instanceof ShulkerBoxBlockEntity shulker)) {
            return null;
        }
        if (awaitingUseRelease || pendingRequestId != -1) {
            return InteractionResult.CONSUME;
        }
        awaitingUseRelease = true;
        ItemStack held = player.getMainHandItem();
        ItemStackTemplate current = shulker.components().get(BadgeData.COMPONENT);
        boolean forceRetrieve = BadgeInput.isShiftDown();
        if (!ClientConfig.badgesEnabled()) {
            if (forceRetrieve) {
                if (current == null) {
                    return InteractionResult.CONSUME;
                }
            } else {
                if (!held.isEmpty()) {
                    player.sendOverlayMessage(Component.translatable("bundle_badges.error.disabled"));
                    return InteractionResult.CONSUME;
                }
                if (current == null) {
                    return InteractionResult.CONSUME;
                }
            }
        }
        if (!ClientPlayNetworking.canSend(WorldBadgeRequest.TYPE)) {
            player.sendOverlayMessage(Component.translatable("bundle_badges.error.unsupported"));
            return InteractionResult.CONSUME;
        }
        var hasher = client.getConnection().decoratedHashOpsGenenerator();
        ItemStack currentStack = current == null ? ItemStack.EMPTY : current.create();
        int requestId = nextRequestId++;
        pendingRequestId = requestId;
        pendingSentAt = System.nanoTime();
        ClientPlayNetworking.send(new WorldBadgeRequest(requestId, pos, hitResult.getDirection(),
                player.getInventory().getSelectedSlot(), forceRetrieve,
                HashedStack.create(held, hasher), HashedStack.create(currentStack, hasher)));
        return InteractionResult.CONSUME;
    }

    private static void complete(Minecraft client, WorldBadgeResult result) {
        if (result.requestId() != pendingRequestId) {
            return;
        }
        pendingRequestId = -1;
        if (!result.error().isEmpty() && client.player != null) {
            client.player.sendOverlayMessage(Component.translatable(result.error()));
        }
    }

    private static void tick(Minecraft client) {
        if (client.getConnection() == null) {
            pendingRequestId = -1;
            nextRequestId = 0;
            awaitingUseRelease = false;
            return;
        }
        if (pendingRequestId != -1 && System.nanoTime() - pendingSentAt > TIMEOUT_NANOS) {
            pendingRequestId = -1;
        }
        if (awaitingUseRelease && !client.options.keyUse.isDown()) {
            awaitingUseRelease = false;
        }
    }
}
