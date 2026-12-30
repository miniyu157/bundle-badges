package dev.bundlebadges.client;

import java.util.List;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;

public final class BadgeTooltip {
    private BadgeTooltip() {
    }

    public static void appendBadgeLine(List<Component> lines, ItemStack stack, Component badgeLine, boolean advanced) {
        if (advanced) {
            String itemId = BuiltInRegistries.ITEM.getKey(stack.getItem()).toString();
            for (int index = lines.size() - 1; index >= 1; index--) {
                if (itemId.equals(lines.get(index).getString())) {
                    lines.add(index, badgeLine);
                    return;
                }
            }
        }
        lines.add(badgeLine);
    }
}
