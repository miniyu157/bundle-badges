package dev.bundlebadges.network;

import dev.bundlebadges.BundleBadges;
import net.minecraft.network.HashedStack;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/** Sorts the bundle on the cursor. Answered with a {@link BundleSortResult}. */
public record CarriedBundleSortRequest(int requestId, int containerId, int stateId,
                                       HashedStack carried) implements CustomPacketPayload {
    public static final Type<CarriedBundleSortRequest> TYPE = new Type<>(BundleBadges.id("sort_carried_bundle"));
    public static final StreamCodec<RegistryFriendlyByteBuf, CarriedBundleSortRequest> STREAM_CODEC =
            StreamCodec.composite(
                    ByteBufCodecs.VAR_INT, CarriedBundleSortRequest::requestId,
                    ByteBufCodecs.VAR_INT, CarriedBundleSortRequest::containerId,
                    ByteBufCodecs.VAR_INT, CarriedBundleSortRequest::stateId,
                    HashedStack.STREAM_CODEC, CarriedBundleSortRequest::carried,
                    CarriedBundleSortRequest::new);

    @Override
    public Type<CarriedBundleSortRequest> type() {
        return TYPE;
    }
}
