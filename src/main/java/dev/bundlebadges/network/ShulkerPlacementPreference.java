package dev.bundlebadges.network;

import dev.bundlebadges.BundleBadges;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

public record ShulkerPlacementPreference(boolean placeOnLid) implements CustomPacketPayload {
    public static final Type<ShulkerPlacementPreference> TYPE =
            new Type<>(BundleBadges.id("shulker_placement_preference"));
    public static final StreamCodec<RegistryFriendlyByteBuf, ShulkerPlacementPreference> STREAM_CODEC =
            StreamCodec.composite(
                    ByteBufCodecs.BOOL, ShulkerPlacementPreference::placeOnLid,
                    ShulkerPlacementPreference::new);

    @Override
    public Type<ShulkerPlacementPreference> type() {
        return TYPE;
    }
}
