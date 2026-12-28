package dev.bundlebadges.client.preview;

import dev.bundlebadges.client.compat.ArtifactsCompat;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffectUtil;
import net.minecraft.world.item.DiscFragmentItem;
import net.minecraft.world.item.HangingEntityItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.alchemy.PotionContents;
import net.minecraft.world.item.component.TooltipDisplay;

public final class SelectedItemDetails {
    private SelectedItemDetails() {
    }

    public static List<Component> lines(ItemStack stack, Item.TooltipContext context) {
        TooltipDisplay display = stack.getOrDefault(DataComponents.TOOLTIP_DISPLAY, TooltipDisplay.DEFAULT);
        if (display.hideTooltip()) {
            return List.of();
        }
        List<Component> lines = new ArrayList<>();
        Item item = stack.getItem();
        if (item instanceof DiscFragmentItem || item instanceof HangingEntityItem) {
            item.appendHoverText(stack, context, display, lines::add, TooltipFlag.NORMAL);
        }
        stack.addToTooltip(DataComponents.TROPICAL_FISH_PATTERN, context, display, lines::add, TooltipFlag.NORMAL);
        stack.addToTooltip(DataComponents.INSTRUMENT, context, display, lines::add, TooltipFlag.NORMAL);
        stack.addToTooltip(DataComponents.MAP_ID, context, display, lines::add, TooltipFlag.NORMAL);
        stack.addToTooltip(DataComponents.BEES, context, display, lines::add, TooltipFlag.NORMAL);
        stack.addToTooltip(DataComponents.BLOCK_STATE, context, display, lines::add, TooltipFlag.NORMAL);
        stack.addToTooltip(DataComponents.WRITTEN_BOOK_CONTENT, context, display, lines::add, TooltipFlag.NORMAL);
        stack.addToTooltip(DataComponents.CHARGED_PROJECTILES, context, display, lines::add, TooltipFlag.NORMAL);
        stack.addToTooltip(DataComponents.FIREWORKS, context, display, lines::add, TooltipFlag.NORMAL);
        stack.addToTooltip(DataComponents.FIREWORK_EXPLOSION, context, display, lines::add, TooltipFlag.NORMAL);
        if (display.shows(DataComponents.POTION_CONTENTS)) {
            var potion = stack.get(DataComponents.POTION_CONTENTS);
            if (potion != null) {
                float scale = stack.getOrDefault(DataComponents.POTION_DURATION_SCALE, 1.0f);
                for (var effect : potion.getAllEffects()) {
                    lines.add(effectLine(effect, scale, context.tickRate()));
                }
            }
        }
        stack.addToTooltip(DataComponents.JUKEBOX_PLAYABLE, context, display, lines::add, TooltipFlag.NORMAL);
        var stored = stack.get(DataComponents.STORED_ENCHANTMENTS);
        if (stored != null && !stored.isEmpty()) {
            stack.addToTooltip(DataComponents.STORED_ENCHANTMENTS, context, display, lines::add, TooltipFlag.NORMAL);
        }
        var enchantments = stack.get(DataComponents.ENCHANTMENTS);
        if (enchantments != null && !enchantments.isEmpty()) {
            stack.addToTooltip(DataComponents.ENCHANTMENTS, context, display, lines::add, TooltipFlag.NORMAL);
        }
        stack.addToTooltip(DataComponents.OMINOUS_BOTTLE_AMPLIFIER, context, display, lines::add, TooltipFlag.NORMAL);
        ArtifactsCompat.appendAbilityDescriptions(stack, context, display, lines::add);
        return List.copyOf(lines);
    }

    private static Component effectLine(MobEffectInstance effect, float scale, float tickRate) {
        var type = effect.getEffect().value();
        Component name = PotionContents.getPotionDescription(effect.getEffect(), effect.getAmplifier());
        if (!type.isInstantaneous() && !effect.endsWithin(20)) {
            name = Component.translatable("potion.withDuration", name,
                    MobEffectUtil.formatDuration(effect, scale, tickRate));
        }
        return name.copy().withStyle(type.getCategory().getTooltipFormatting());
    }
}
