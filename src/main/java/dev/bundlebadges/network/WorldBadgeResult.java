package dev.bundlebadges.network;

import dev.bundlebadges.BundleBadges;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

public record WorldBadgeResult(int requestId, String error) implements CustomPacketPayload {
    public static final Type<WorldBadgeResult> TYPE = new Type<>(BundleBadges.id("world_badge_result"));
    public static final StreamCodec<RegistryFriendlyByteBuf, WorldBadgeResult> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_INT, WorldBadgeResult::requestId,
            ByteBufCodecs.STRING_UTF8, WorldBadgeResult::error,
            WorldBadgeResult::new);

    @Override
    public Type<WorldBadgeResult> type() {
        return TYPE;
    }
}
