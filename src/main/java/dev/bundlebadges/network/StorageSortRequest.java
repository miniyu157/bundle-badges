package dev.bundlebadges.network;

import dev.bundlebadges.BundleBadges;
import net.minecraft.network.HashedStack;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/** Sorts an Item Interactions storage item in a slot or on the cursor. Answered with a {@link BundleSortResult}. */
public record StorageSortRequest(int requestId, int containerId, int stateId, int slotId, boolean carried,
                                 HashedStack target) implements CustomPacketPayload {
    public static final Type<StorageSortRequest> TYPE = new Type<>(BundleBadges.id("sort_storage"));
    public static final StreamCodec<RegistryFriendlyByteBuf, StorageSortRequest> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_INT, StorageSortRequest::requestId,
            ByteBufCodecs.VAR_INT, StorageSortRequest::containerId,
            ByteBufCodecs.VAR_INT, StorageSortRequest::stateId,
            ByteBufCodecs.VAR_INT, StorageSortRequest::slotId,
            ByteBufCodecs.BOOL, StorageSortRequest::carried,
            HashedStack.STREAM_CODEC, StorageSortRequest::target,
            StorageSortRequest::new);

    @Override
    public Type<StorageSortRequest> type() {
        return TYPE;
    }
}
