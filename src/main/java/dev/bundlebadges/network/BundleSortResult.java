package dev.bundlebadges.network;

import dev.bundlebadges.BundleBadges;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

public record BundleSortResult(int requestId, String error) implements CustomPacketPayload {
    public static final Type<BundleSortResult> TYPE = new Type<>(BundleBadges.id("sort_result"));
    public static final StreamCodec<RegistryFriendlyByteBuf, BundleSortResult> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_INT, BundleSortResult::requestId,
            ByteBufCodecs.STRING_UTF8, BundleSortResult::error,
            BundleSortResult::new);

    @Override
    public Type<BundleSortResult> type() {
        return TYPE;
    }
}
