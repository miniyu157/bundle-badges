package dev.bundlebadges.client.preview;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffectUtil;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.alchemy.PotionContents;

public final class SelectedItemDetails {
    private SelectedItemDetails() {
    }

    public static List<Component> lines(ItemStack stack, Item.TooltipContext context) {
        List<Component> lines = new ArrayList<>();
        var stored = stack.get(DataComponents.STORED_ENCHANTMENTS);
        if (stored != null) {
            stored.addToTooltip(context, lines::add, TooltipFlag.NORMAL, stack);
        }
        var enchantments = stack.get(DataComponents.ENCHANTMENTS);
        if (enchantments != null) {
            enchantments.addToTooltip(context, lines::add, TooltipFlag.NORMAL, stack);
        }
        var potion = stack.get(DataComponents.POTION_CONTENTS);
        if (potion != null) {
            float scale = stack.getOrDefault(DataComponents.POTION_DURATION_SCALE, 1.0f);
            for (var effect : potion.getAllEffects()) {
                lines.add(effectLine(effect, scale, context.tickRate()));
            }
        }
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
