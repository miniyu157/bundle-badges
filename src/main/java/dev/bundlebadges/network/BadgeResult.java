package dev.bundlebadges.network;

import dev.bundlebadges.BundleBadges;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

public record BadgeResult(int requestId, String error) implements CustomPacketPayload {
    public static final Type<BadgeResult> TYPE = new Type<>(
            Identifier.fromNamespaceAndPath(BundleBadges.MOD_ID, "badge_result"));
    public static final StreamCodec<RegistryFriendlyByteBuf, BadgeResult> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_INT, BadgeResult::requestId,
            ByteBufCodecs.STRING_UTF8, BadgeResult::error,
            BadgeResult::new);

    @Override
    public Type<BadgeResult> type() {
        return TYPE;
    }
}
