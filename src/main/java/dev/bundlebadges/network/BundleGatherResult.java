package dev.bundlebadges.network;

import dev.bundlebadges.BundleBadges;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

public record BundleGatherResult(int requestId, String error) implements CustomPacketPayload {
    public static final Type<BundleGatherResult> TYPE = new Type<>(BundleBadges.id("gather_result"));
    public static final StreamCodec<RegistryFriendlyByteBuf, BundleGatherResult> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_INT, BundleGatherResult::requestId,
            ByteBufCodecs.STRING_UTF8, BundleGatherResult::error,
            BundleGatherResult::new);

    @Override
    public Type<BundleGatherResult> type() {
        return TYPE;
    }
}
