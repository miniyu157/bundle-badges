package dev.bundlebadges.network;

import dev.bundlebadges.BundleBadges;
import net.minecraft.network.HashedStack;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/**
 * Deposits matching items from the carried portable container into the hovered portable container at {@code slotId}
 * (which may be empty). When {@code dumpAll} is true, deposits all allowed items regardless of existing contents.
 * Answered with a {@link BundleGatherResult}.
 */
public record PortableDepositRequest(int requestId, int containerId, int stateId, int slotId,
                                     HashedStack carried, HashedStack target, boolean ignoreDurability,
                                     boolean dumpAll) implements CustomPacketPayload {
    public static final Type<PortableDepositRequest> TYPE = new Type<>(BundleBadges.id("deposit_portable"));
    public static final StreamCodec<RegistryFriendlyByteBuf, PortableDepositRequest> STREAM_CODEC =
            StreamCodec.composite(
                    ByteBufCodecs.VAR_INT, PortableDepositRequest::requestId,
                    ByteBufCodecs.VAR_INT, PortableDepositRequest::containerId,
                    ByteBufCodecs.VAR_INT, PortableDepositRequest::stateId,
                    ByteBufCodecs.VAR_INT, PortableDepositRequest::slotId,
                    HashedStack.STREAM_CODEC, PortableDepositRequest::carried,
                    HashedStack.STREAM_CODEC, PortableDepositRequest::target,
                    ByteBufCodecs.BOOL, PortableDepositRequest::ignoreDurability,
                    ByteBufCodecs.BOOL, PortableDepositRequest::dumpAll,
                    PortableDepositRequest::new);

    @Override
    public Type<PortableDepositRequest> type() {
        return TYPE;
    }
}
