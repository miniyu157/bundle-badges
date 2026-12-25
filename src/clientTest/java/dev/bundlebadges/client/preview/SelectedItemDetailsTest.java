package dev.bundlebadges.client.preview;

import static dev.bundlebadges.test.TestSupport.check;

import java.util.List;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.Registries;
import net.minecraft.data.registries.VanillaRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffectUtil;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.alchemy.PotionContents;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.item.enchantment.ItemEnchantments;
import org.apache.commons.lang3.math.Fraction;

public final class SelectedItemDetailsTest {
    private SelectedItemDetailsTest() {
    }

    public static void run() {
        //? if >=26.3 {
        var lookup = VanillaRegistries.createWorldLookup();
        //?} else {
        /*var lookup = VanillaRegistries.createLookup();
        *///?}
        var context = Item.TooltipContext.EMPTY;
        var sharpness = net.minecraft.core.Holder.direct(
                lookup.lookupOrThrow(Registries.ENCHANTMENT).getOrThrow(Enchantments.SHARPNESS).value());
        var enchantments = new ItemEnchantments.Mutable(ItemEnchantments.EMPTY);
        enchantments.set(sharpness, 5);
        ItemStack book = new ItemStack(Items.ENCHANTED_BOOK);
        book.set(DataComponents.STORED_ENCHANTMENTS, enchantments.toImmutable());
        List<Component> bookLines = SelectedItemDetails.lines(book, context);
        check(bookLines.size() == 1, "Book adds only its enchantment line");
        check(bookLines.getFirst().equals(Enchantment.getFullname(sharpness, 5)), "Book keeps enchantment level and style");
        for (var item : List.of(Items.DIAMOND_SWORD, Items.DIAMOND_PICKAXE, Items.DIAMOND_CHESTPLATE)) {
            ItemStack equipment = new ItemStack(item);
            equipment.set(DataComponents.ENCHANTMENTS, enchantments.toImmutable());
            check(SelectedItemDetails.lines(equipment, context).equals(bookLines), "Equipment adds enchantments without attribute descriptions");
        }
        check(SelectedItemDetails.lines(new ItemStack(Items.STONE), context).isEmpty(), "Ordinary item adds no details");
        var speed = new MobEffectInstance(MobEffects.SPEED, 1200, 1);
        for (var item : List.of(Items.POTION, Items.SPLASH_POTION, Items.LINGERING_POTION, Items.TIPPED_ARROW)) {
            ItemStack potion = new ItemStack(item);
            potion.set(DataComponents.POTION_CONTENTS, PotionContents.EMPTY.withEffectAdded(speed));
            float scale = potion.getOrDefault(DataComponents.POTION_DURATION_SCALE, 1.0f);
            var lines = SelectedItemDetails.lines(potion, context);
            Component expected = Component.translatable("potion.withDuration",
                    PotionContents.getPotionDescription(MobEffects.SPEED, 1),
                    MobEffectUtil.formatDuration(speed, scale, context.tickRate()))
                    .withStyle(MobEffects.SPEED.value().getCategory().getTooltipFormatting());
            check(lines.size() == 1 && lines.getFirst().equals(expected), "Potion and arrow use original duration scale and level");
        }
        ItemStack instant = new ItemStack(Items.POTION);
        instant.set(DataComponents.POTION_CONTENTS, PotionContents.EMPTY.withEffectAdded(
                new MobEffectInstance(MobEffects.INSTANT_HEALTH, 1, 1)));
        check(SelectedItemDetails.lines(instant, context).getFirst().equals(
                PotionContents.getPotionDescription(MobEffects.INSTANT_HEALTH, 1)
                        .withStyle(MobEffects.INSTANT_HEALTH.value().getCategory().getTooltipFormatting())),
                "Instant effects omit duration");
        var leftTop = PreviewLayout.BOUNDED_POSITIONER.positionTooltip(400, 240, -40, -80, 150, 80);
        check(leftTop.x() >= 0 && leftTop.y() >= 0 && leftTop.x() + 150 <= 400 && leftTop.y() + 80 <= 240,
                "Preview clamps top and left edges within the screen");
        var rightBottom = PreviewLayout.BOUNDED_POSITIONER.positionTooltip(400, 240, 390, 230, 150, 80);
        check(rightBottom.x() >= 0 && rightBottom.y() >= 0 && rightBottom.x() + 150 <= 400 && rightBottom.y() + 80 <= 240,
                "Preview clamps right and bottom edges within the screen");
        var inside = PreviewLayout.BOUNDED_POSITIONER.positionTooltip(400, 240, 100, 60, 150, 80);
        check(inside.x() == 100 && inside.y() == 60, "In-bounds preview keeps its position");

        ItemStack enchantedSword = new ItemStack(Items.DIAMOND_SWORD);
        enchantedSword.set(DataComponents.ENCHANTMENTS, enchantments.toImmutable());
        var nonBundleDetails = PreviewLayout.detailLines(enchantedSword, null, context, true, true);
        check(nonBundleDetails.equals(bookLines), "Non-bundle storage omits weight hints and keeps enchantment details");
        var bundleDetails = PreviewLayout.detailLines(enchantedSword, Fraction.ONE, context, true, true);
        check(bundleDetails.size() == 2 && bundleDetails.getLast().equals(bookLines.getFirst()),
                "Bundle preview keeps weight hint followed by enchantment details");
        check(PreviewLayout.detailLines(new ItemStack(Items.DIAMOND_SWORD), null, context, true, true).isEmpty(),
                "Unenchanted heavy item in non-bundle storage adds no lines");
        check(PreviewLayout.detailLines(new ItemStack(Items.ENDER_PEARL), null, context, true, true).isEmpty(),
                "Ender pearl in non-bundle storage adds no lines");
        check(PreviewLayout.detailLines(enchantedSword, null, context, true, false).isEmpty(),
                "Disabling item details suppresses enchantments in non-bundle storage");
        check(PreviewLayout.detailLines(instant, null, context, true, false).isEmpty(),
                "Disabling item details suppresses potion effects in non-bundle storage");
    }
}
