package dev.bundlebadges.network;

import dev.bundlebadges.BundleBadges;
import net.minecraft.network.HashedStack;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/**
 * Gathers into the bundle on the cursor from the container of the hovered slot {@code slotId}, leaving out
 * {@code lockedSlots} as in {@link BundleGatherRequest}. Answered with a {@link BundleGatherResult}.
 */
public record CarriedBundleGatherRequest(int requestId, int containerId, int stateId, int slotId, HashedStack carried,
                                         long lockedSlots, boolean ignoreDurability) implements CustomPacketPayload {
    public static final Type<CarriedBundleGatherRequest> TYPE = new Type<>(BundleBadges.id("gather_carried_bundle_v2"));
    public static final StreamCodec<RegistryFriendlyByteBuf, CarriedBundleGatherRequest> STREAM_CODEC =
            StreamCodec.composite(
                    ByteBufCodecs.VAR_INT, CarriedBundleGatherRequest::requestId,
                    ByteBufCodecs.VAR_INT, CarriedBundleGatherRequest::containerId,
                    ByteBufCodecs.VAR_INT, CarriedBundleGatherRequest::stateId,
                    ByteBufCodecs.VAR_INT, CarriedBundleGatherRequest::slotId,
                    HashedStack.STREAM_CODEC, CarriedBundleGatherRequest::carried,
                    ByteBufCodecs.VAR_LONG, CarriedBundleGatherRequest::lockedSlots,
                    ByteBufCodecs.BOOL, CarriedBundleGatherRequest::ignoreDurability,
                    CarriedBundleGatherRequest::new);

    @Override
    public Type<CarriedBundleGatherRequest> type() {
        return TYPE;
    }
}
