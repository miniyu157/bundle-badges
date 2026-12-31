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
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ItemStackTemplate;

public final class BadgeData {
    public static final String INVALID_BADGE = "bundle_badges.error.invalid_badge";
    public static final String INVALID_BADGE_NESTED = "bundle_badges.error.invalid_badge_nested";
    public static final String INVALID_BADGE_NON_EMPTY = "bundle_badges.error.invalid_badge_non_empty";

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
            BuiltInRegistries.DATA_COMPONENT_TYPE, BundleBadges.id("badge"),
            DataComponentType.<ItemStackTemplate>builder().persistent(CODEC)
                    .networkSynchronized(STREAM_CODEC).build());

    private BadgeData() {
    }

    public static void initialize() {
    }

    public static ItemStack badgeStack(ItemStack target) {
        if (target == null || target.isEmpty() || !BadgeTarget.is(target)) {
            return ItemStack.EMPTY;
        }
        ItemStackTemplate badge = target.get(COMPONENT);
        return badge == null ? ItemStack.EMPTY : badge.create();
    }

    public static boolean hasBadge(ItemStack target) {
        return !badgeStack(target).isEmpty();
    }

    public static boolean canUseAsBadge(ItemStack stack) {
        return badgeRejectionError(stack).isEmpty();
    }

    public static String badgeRejectionError(ItemStack stack) {
        // The badge is stored inside its target, so items that refuse to enter containers, such as shulker boxes
        // and modded backpacks, would otherwise be smuggled into one.
        if (!stack.getItem().canFitInsideContainerItems()) {
            return INVALID_BADGE;
        }
        if (stack.has(COMPONENT)) {
            return INVALID_BADGE_NESTED;
        }
        var bundle = stack.get(DataComponents.BUNDLE_CONTENTS);
        if (bundle != null && !bundle.isEmpty()) {
            return INVALID_BADGE_NON_EMPTY;
        }
        var container = stack.get(DataComponents.CONTAINER);
        return container != null && container.nonEmptyItems().iterator().hasNext() ? INVALID_BADGE_NON_EMPTY : "";
    }
}
