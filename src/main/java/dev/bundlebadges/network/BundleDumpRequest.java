package dev.bundlebadges.network;

import dev.bundlebadges.BundleBadges;
import net.minecraft.network.HashedStack;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/** The bundle to empty and the hovered slot that determines the destination container. */
public record BundleDumpRequest(int requestId, int containerId, int stateId, int slotId, boolean carried,
                                HashedStack bundle, long lockedSlots, boolean ignoreDurability) implements CustomPacketPayload {
    public static final Type<BundleDumpRequest> TYPE = new Type<>(BundleBadges.id("dump_bundle_v2"));
    public static final StreamCodec<RegistryFriendlyByteBuf, BundleDumpRequest> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_INT, BundleDumpRequest::requestId,
            ByteBufCodecs.VAR_INT, BundleDumpRequest::containerId,
            ByteBufCodecs.VAR_INT, BundleDumpRequest::stateId,
            ByteBufCodecs.VAR_INT, BundleDumpRequest::slotId,
            ByteBufCodecs.BOOL, BundleDumpRequest::carried,
            HashedStack.STREAM_CODEC, BundleDumpRequest::bundle,
            ByteBufCodecs.VAR_LONG, BundleDumpRequest::lockedSlots,
            ByteBufCodecs.BOOL, BundleDumpRequest::ignoreDurability,
            BundleDumpRequest::new);

    @Override
    public Type<BundleDumpRequest> type() {
        return TYPE;
    }
}
