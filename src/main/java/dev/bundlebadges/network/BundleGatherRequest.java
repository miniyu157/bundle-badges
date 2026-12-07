package dev.bundlebadges.network;

import dev.bundlebadges.BundleBadges;
import net.minecraft.network.HashedStack;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

public record BundleGatherRequest(int requestId, int containerId, int stateId, int slotId,
                                  HashedStack target) implements CustomPacketPayload {
    public static final Type<BundleGatherRequest> TYPE = new Type<>(BundleBadges.id("gather_bundle"));
    public static final StreamCodec<RegistryFriendlyByteBuf, BundleGatherRequest> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_INT, BundleGatherRequest::requestId,
            ByteBufCodecs.VAR_INT, BundleGatherRequest::containerId,
            ByteBufCodecs.VAR_INT, BundleGatherRequest::stateId,
            ByteBufCodecs.VAR_INT, BundleGatherRequest::slotId,
            HashedStack.STREAM_CODEC, BundleGatherRequest::target,
            BundleGatherRequest::new);

    @Override
    public Type<BundleGatherRequest> type() {
        return TYPE;
    }
}
