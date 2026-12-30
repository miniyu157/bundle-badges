package dev.bundlebadges.client;

import static dev.bundlebadges.test.TestSupport.check;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

public final class BadgeTooltipTest {
    private BadgeTooltipTest() {
    }

    public static void run() {
        ItemStack shulker = new ItemStack(Items.SHULKER_BOX);
        Component badge = Component.literal("Badge: Diamond Sword");

        List<Component> normal = new ArrayList<>(List.of(Component.literal("Shulker Box")));
        BadgeTooltip.appendBadgeLine(normal, shulker, badge, false);
        check(normal.size() == 2 && normal.getLast().equals(badge),
                "Non-advanced tooltip appends badge line at the end");

        List<Component> advanced = new ArrayList<>(List.of(
                Component.literal("Shulker Box"),
                Component.literal("minecraft:shulker_box").withStyle(ChatFormatting.DARK_GRAY),
                Component.literal("15 components").withStyle(ChatFormatting.DARK_GRAY)));
        BadgeTooltip.appendBadgeLine(advanced, shulker, badge, true);
        check(advanced.size() == 4
                        && advanced.get(1).equals(badge)
                        && advanced.get(2).getString().equals("minecraft:shulker_box")
                        && advanced.get(3).getString().equals("15 components"),
                "Advanced tooltip inserts badge line immediately before item ID and component count");

        List<Component> advancedNoId = new ArrayList<>(List.of(Component.literal("Shulker Box")));
        BadgeTooltip.appendBadgeLine(advancedNoId, shulker, badge, true);
        check(advancedNoId.size() == 2 && advancedNoId.getLast().equals(badge),
                "Advanced tooltip without item ID falls back to appending at the end");
    }
}
