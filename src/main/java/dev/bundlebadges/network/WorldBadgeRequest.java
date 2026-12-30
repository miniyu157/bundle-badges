package dev.bundlebadges.network;

import dev.bundlebadges.BundleBadges;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.HashedStack;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

public record WorldBadgeRequest(int requestId, BlockPos pos, Direction face, int selectedSlot,
                                boolean forceRetrieve, HashedStack heldItem,
                                HashedStack currentBadge) implements CustomPacketPayload {
    public static final Type<WorldBadgeRequest> TYPE = new Type<>(BundleBadges.id("edit_world_badge"));
    public static final StreamCodec<RegistryFriendlyByteBuf, WorldBadgeRequest> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_INT, WorldBadgeRequest::requestId,
            BlockPos.STREAM_CODEC, WorldBadgeRequest::pos,
            Direction.STREAM_CODEC, WorldBadgeRequest::face,
            ByteBufCodecs.VAR_INT, WorldBadgeRequest::selectedSlot,
            ByteBufCodecs.BOOL, WorldBadgeRequest::forceRetrieve,
            HashedStack.STREAM_CODEC, WorldBadgeRequest::heldItem,
            HashedStack.STREAM_CODEC, WorldBadgeRequest::currentBadge,
            WorldBadgeRequest::new);

    @Override
    public Type<WorldBadgeRequest> type() {
        return TYPE;
    }
}
