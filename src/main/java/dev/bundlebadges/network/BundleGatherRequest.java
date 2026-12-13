package dev.bundlebadges.network;

import dev.bundlebadges.BundleBadges;
import dev.bundlebadges.gathering.GatherScope;
import net.minecraft.network.HashedStack;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/** {@code lockedSlots} marks player inventory indices to leave alone, as built by {@link GatherScope#lockMask}. */
public record BundleGatherRequest(int requestId, int containerId, int stateId, int slotId, HashedStack target,
                                  long lockedSlots, boolean ignoreDurability) implements CustomPacketPayload {
    public static final Type<BundleGatherRequest> TYPE = new Type<>(BundleBadges.id("gather_bundle_v2"));
    public static final StreamCodec<RegistryFriendlyByteBuf, BundleGatherRequest> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_INT, BundleGatherRequest::requestId,
            ByteBufCodecs.VAR_INT, BundleGatherRequest::containerId,
            ByteBufCodecs.VAR_INT, BundleGatherRequest::stateId,
            ByteBufCodecs.VAR_INT, BundleGatherRequest::slotId,
            HashedStack.STREAM_CODEC, BundleGatherRequest::target,
            ByteBufCodecs.VAR_LONG, BundleGatherRequest::lockedSlots,
            ByteBufCodecs.BOOL, BundleGatherRequest::ignoreDurability,
            BundleGatherRequest::new);

    @Override
    public Type<BundleGatherRequest> type() {
        return TYPE;
    }
}
