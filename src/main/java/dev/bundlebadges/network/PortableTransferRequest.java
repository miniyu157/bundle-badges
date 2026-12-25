package dev.bundlebadges.network;

import dev.bundlebadges.BundleBadges;
import net.minecraft.network.HashedStack;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/**
 * Transfers matching items between the carried portable container and the hovered portable container at
 * {@code slotId}. When {@code dump} is false, gathers from hovered into carried; otherwise deposits from carried into
 * hovered. Answered with a {@link BundleGatherResult}.
 */
public record PortableTransferRequest(int requestId, int containerId, int stateId, int slotId, boolean dump,
                                      HashedStack carried, HashedStack target,
                                      boolean ignoreDurability) implements CustomPacketPayload {
    public static final Type<PortableTransferRequest> TYPE = new Type<>(BundleBadges.id("transfer_portable"));
    public static final StreamCodec<RegistryFriendlyByteBuf, PortableTransferRequest> STREAM_CODEC =
            StreamCodec.composite(
                    ByteBufCodecs.VAR_INT, PortableTransferRequest::requestId,
                    ByteBufCodecs.VAR_INT, PortableTransferRequest::containerId,
                    ByteBufCodecs.VAR_INT, PortableTransferRequest::stateId,
                    ByteBufCodecs.VAR_INT, PortableTransferRequest::slotId,
                    ByteBufCodecs.BOOL, PortableTransferRequest::dump,
                    HashedStack.STREAM_CODEC, PortableTransferRequest::carried,
                    HashedStack.STREAM_CODEC, PortableTransferRequest::target,
                    ByteBufCodecs.BOOL, PortableTransferRequest::ignoreDurability,
                    PortableTransferRequest::new);

    @Override
    public Type<PortableTransferRequest> type() {
        return TYPE;
    }
}
