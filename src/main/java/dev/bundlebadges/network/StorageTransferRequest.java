package dev.bundlebadges.network;

import dev.bundlebadges.BundleBadges;
import dev.bundlebadges.gathering.GatherScope;
import net.minecraft.network.HashedStack;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/**
 * Gathers into or deposits from an Item Interactions storage item in a slot or on the cursor, leaving out
 * {@code lockedSlots} as built by {@link GatherScope#lockMask}. Answered with a {@link BundleGatherResult}.
 */
public record StorageTransferRequest(int requestId, int containerId, int stateId, int slotId, boolean carried,
                                     boolean dump, HashedStack target, long lockedSlots,
                                     boolean ignoreDurability) implements CustomPacketPayload {
    public static final Type<StorageTransferRequest> TYPE = new Type<>(BundleBadges.id("transfer_storage"));
    public static final StreamCodec<RegistryFriendlyByteBuf, StorageTransferRequest> STREAM_CODEC =
            StreamCodec.composite(
                    ByteBufCodecs.VAR_INT, StorageTransferRequest::requestId,
                    ByteBufCodecs.VAR_INT, StorageTransferRequest::containerId,
                    ByteBufCodecs.VAR_INT, StorageTransferRequest::stateId,
                    ByteBufCodecs.VAR_INT, StorageTransferRequest::slotId,
                    ByteBufCodecs.BOOL, StorageTransferRequest::carried,
                    ByteBufCodecs.BOOL, StorageTransferRequest::dump,
                    HashedStack.STREAM_CODEC, StorageTransferRequest::target,
                    ByteBufCodecs.VAR_LONG, StorageTransferRequest::lockedSlots,
                    ByteBufCodecs.BOOL, StorageTransferRequest::ignoreDurability,
                    StorageTransferRequest::new);

    @Override
    public Type<StorageTransferRequest> type() {
        return TYPE;
    }
}
