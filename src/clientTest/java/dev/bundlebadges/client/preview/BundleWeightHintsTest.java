package dev.bundlebadges.client.preview;

import static dev.bundlebadges.test.TestSupport.check;

import dev.bundlebadges.client.preview.BundleWeightHints.Level;
import java.util.List;
import java.util.Optional;
import net.minecraft.ChatFormatting;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ItemStackTemplate;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.BundleContents;
import org.apache.commons.lang3.math.Fraction;

public final class BundleWeightHintsTest {
    private BundleWeightHintsTest() {
    }

    public static void run() {
        check(BundleWeightHints.level(ItemStack.EMPTY) == Level.REGULAR, "Empty preview slots have no tint");
        check(BundleWeightHints.line(ItemStack.EMPTY, Fraction.ONE).isEmpty(), "Empty slots add no weight line");

        ItemStack stone = new ItemStack(Items.STONE, 64);
        check(BundleWeightHints.level(stone) == Level.REGULAR, "Items stacking to 64 are regular");
        check(BundleWeightHints.line(stone, Fraction.ONE).isEmpty(), "Regular items add no weight line");

        ItemStack pearls = new ItemStack(Items.ENDER_PEARL, 12);
        check(BundleWeightHints.level(pearls) == Level.HEAVY, "Items stacking to 16 are heavy");
        check(BundleWeightHints.line(pearls, Fraction.ONE).equals(Optional.of(
                        line("bundle_badges.preview.weight", "×4", ChatFormatting.GOLD, "75%"))),
                "Heavy entry shows its multiple and share of the bundle");

        ItemStack sword = new ItemStack(Items.DIAMOND_SWORD);
        check(BundleWeightHints.level(sword) == Level.WHOLE_BUNDLE, "Unstackable items fill a whole bundle");
        check(BundleWeightHints.line(sword, Fraction.ONE).equals(Optional.of(
                        line("bundle_badges.preview.weight.single", "×64", ChatFormatting.RED, "100%"))),
                "Single item leaves out the per-item wording");
        check(BundleWeightHints.line(sword, Fraction.getFraction(4, 1)).equals(Optional.of(
                        line("bundle_badges.preview.weight.single", "×64", ChatFormatting.RED, "25%"))),
                "Share follows a larger capacity");

        ItemStack emptyBundle = new ItemStack(Items.BUNDLE);
        check(BundleWeightHints.level(emptyBundle) == Level.HEAVY, "Empty nested bundle is heavy");
        ItemStack nested = new ItemStack(Items.BUNDLE);
        nested.set(DataComponents.BUNDLE_CONTENTS, new BundleContents(List.of(new ItemStackTemplate(Items.STONE, 1))));
        check(BundleWeightHints.line(nested, Fraction.ONE).equals(Optional.of(
                        line("bundle_badges.preview.weight.single", "×5", ChatFormatting.GOLD, "7.8%"))),
                "Nested bundle adds its contents to its own weight");

        ItemStack custom = new ItemStack(Items.STONE, 10);
        custom.set(DataComponents.MAX_STACK_SIZE, 10);
        check(BundleWeightHints.line(custom, Fraction.ONE).equals(Optional.of(
                        line("bundle_badges.preview.weight", "×6.4", ChatFormatting.GOLD, "100%"))),
                "Custom stack sizes give fractional multiples");
        ItemStack large = new ItemStack(Items.STONE);
        large.set(DataComponents.MAX_STACK_SIZE, 99);
        check(BundleWeightHints.level(large) == Level.REGULAR, "Items stacking past 64 are regular");

        check(BundleWeightHints.number(33.333).equals("33.3"), "Numbers keep one decimal place");
        check(BundleWeightHints.number(74.96).equals("75"), "Whole numbers leave out the decimal");
    }

    private static Component line(String key, String multiple, ChatFormatting format, String share) {
        return Component.translatable(key, Component.literal(multiple).withStyle(format), share)
                .withStyle(ChatFormatting.GRAY);
    }
}
