package dev.bundlebadges.network;

import dev.bundlebadges.BundleBadges;
import net.minecraft.network.HashedStack;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

public record BundleSortRequest(int requestId, int containerId, int stateId, int slotId,
                                HashedStack target) implements CustomPacketPayload {
    public static final Type<BundleSortRequest> TYPE = new Type<>(BundleBadges.id("sort_bundle"));
    public static final StreamCodec<RegistryFriendlyByteBuf, BundleSortRequest> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_INT, BundleSortRequest::requestId,
            ByteBufCodecs.VAR_INT, BundleSortRequest::containerId,
            ByteBufCodecs.VAR_INT, BundleSortRequest::stateId,
            ByteBufCodecs.VAR_INT, BundleSortRequest::slotId,
            HashedStack.STREAM_CODEC, BundleSortRequest::target,
            BundleSortRequest::new);

    @Override
    public Type<BundleSortRequest> type() {
        return TYPE;
    }
}
