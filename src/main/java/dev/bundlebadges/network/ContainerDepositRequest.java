package dev.bundlebadges.network;

import dev.bundlebadges.BundleBadges;
import net.minecraft.network.HashedStack;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/** Deposits matching items (or all items on second confirmation) from a bundle or storage item into a container scope. */
public record ContainerDepositRequest(int requestId, int containerId, int stateId, int slotId, boolean carried,
                                      HashedStack target, long lockedSlots, boolean ignoreDurability,
                                      boolean dumpAll) implements CustomPacketPayload {
    public static final Type<ContainerDepositRequest> TYPE = new Type<>(BundleBadges.id("deposit_container"));
    public static final StreamCodec<RegistryFriendlyByteBuf, ContainerDepositRequest> STREAM_CODEC =
            StreamCodec.composite(
                    ByteBufCodecs.VAR_INT, ContainerDepositRequest::requestId,
                    ByteBufCodecs.VAR_INT, ContainerDepositRequest::containerId,
                    ByteBufCodecs.VAR_INT, ContainerDepositRequest::stateId,
                    ByteBufCodecs.VAR_INT, ContainerDepositRequest::slotId,
                    ByteBufCodecs.BOOL, ContainerDepositRequest::carried,
                    HashedStack.STREAM_CODEC, ContainerDepositRequest::target,
                    ByteBufCodecs.VAR_LONG, ContainerDepositRequest::lockedSlots,
                    ByteBufCodecs.BOOL, ContainerDepositRequest::ignoreDurability,
                    ByteBufCodecs.BOOL, ContainerDepositRequest::dumpAll,
                    ContainerDepositRequest::new);

    @Override
    public Type<ContainerDepositRequest> type() {
        return TYPE;
    }
}
