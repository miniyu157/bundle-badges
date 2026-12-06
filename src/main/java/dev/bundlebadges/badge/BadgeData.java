package dev.bundlebadges.badge;

import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import dev.bundlebadges.BundleBadges;
import io.netty.handler.codec.DecoderException;
import io.netty.handler.codec.EncoderException;
import net.minecraft.core.Registry;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.BundleItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ItemStackTemplate;

public final class BadgeData {
    public static final Codec<ItemStackTemplate> CODEC = ItemStackTemplate.CODEC.validate(
            value -> value.count() == 1 ? DataResult.success(value)
                    : DataResult.error(() -> "A badge must contain exactly one item"));
    public static final StreamCodec<RegistryFriendlyByteBuf, ItemStackTemplate> STREAM_CODEC = new StreamCodec<>() {
        @Override
        public ItemStackTemplate decode(RegistryFriendlyByteBuf buffer) {
            ItemStackTemplate value = ItemStackTemplate.STREAM_CODEC.decode(buffer);
            if (value.count() != 1) {
                throw new DecoderException("A badge must contain exactly one item");
            }
            return value;
        }

        @Override
        public void encode(RegistryFriendlyByteBuf buffer, ItemStackTemplate value) {
            if (value.count() != 1) {
                throw new EncoderException("A badge must contain exactly one item");
            }
            ItemStackTemplate.STREAM_CODEC.encode(buffer, value);
        }
    };
    public static final DataComponentType<ItemStackTemplate> COMPONENT = Registry.register(
            BuiltInRegistries.DATA_COMPONENT_TYPE,
            Identifier.fromNamespaceAndPath(BundleBadges.MOD_ID, "badge"),
            DataComponentType.<ItemStackTemplate>builder().persistent(CODEC)
                    .networkSynchronized(STREAM_CODEC).build());

    private BadgeData() {
    }

    public static void initialize() {
    }

    public static boolean isBundle(ItemStack stack) {
        return stack.getItem() instanceof BundleItem;
    }

    public static boolean canUseAsBadge(ItemStack stack) {
        if (stack.has(COMPONENT)) {
            return false;
        }
        var bundle = stack.get(DataComponents.BUNDLE_CONTENTS);
        if (bundle != null && !bundle.isEmpty()) {
            return false;
        }
        var container = stack.get(DataComponents.CONTAINER);
        return container == null || !container.nonEmptyItems().iterator().hasNext();
    }
}
