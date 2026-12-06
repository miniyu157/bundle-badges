package dev.bundlebadges.network;

import dev.bundlebadges.BundleBadges;
import net.minecraft.network.HashedStack;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

public record BadgeRequest(int requestId, int containerId, int stateId, int slotId,
                           HashedStack target, HashedStack carried) implements CustomPacketPayload {
    public static final Type<BadgeRequest> TYPE = new Type<>(
            Identifier.fromNamespaceAndPath(BundleBadges.MOD_ID, "edit_badge"));
    public static final StreamCodec<RegistryFriendlyByteBuf, BadgeRequest> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_INT, BadgeRequest::requestId,
            ByteBufCodecs.VAR_INT, BadgeRequest::containerId,
            ByteBufCodecs.VAR_INT, BadgeRequest::stateId,
            ByteBufCodecs.VAR_INT, BadgeRequest::slotId,
            HashedStack.STREAM_CODEC, BadgeRequest::target,
            HashedStack.STREAM_CODEC, BadgeRequest::carried,
            BadgeRequest::new);

    @Override
    public Type<BadgeRequest> type() {
        return TYPE;
    }
}
