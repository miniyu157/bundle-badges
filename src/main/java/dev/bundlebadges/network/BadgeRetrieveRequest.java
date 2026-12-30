package dev.bundlebadges.network;

import dev.bundlebadges.BundleBadges;
import net.minecraft.network.HashedStack;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

public record BadgeRetrieveRequest(int requestId, int containerId, int stateId, int slotId,
                                   HashedStack target, HashedStack carried) implements CustomPacketPayload {
    public static final Type<BadgeRetrieveRequest> TYPE = new Type<>(BundleBadges.id("retrieve_badge"));
    public static final StreamCodec<RegistryFriendlyByteBuf, BadgeRetrieveRequest> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_INT, BadgeRetrieveRequest::requestId,
            ByteBufCodecs.VAR_INT, BadgeRetrieveRequest::containerId,
            ByteBufCodecs.VAR_INT, BadgeRetrieveRequest::stateId,
            ByteBufCodecs.VAR_INT, BadgeRetrieveRequest::slotId,
            HashedStack.STREAM_CODEC, BadgeRetrieveRequest::target,
            HashedStack.STREAM_CODEC, BadgeRetrieveRequest::carried,
            BadgeRetrieveRequest::new);

    @Override
    public Type<BadgeRetrieveRequest> type() {
        return TYPE;
    }
}
