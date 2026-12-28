package dev.bundlebadges.client.preview;

import static dev.bundlebadges.test.TestSupport.check;

import it.unimi.dsi.fastutil.ints.IntList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.Registries;
import net.minecraft.data.registries.VanillaRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.server.network.Filterable;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffectUtil;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.animal.fish.TropicalFish;
import net.minecraft.world.entity.decoration.painting.PaintingVariants;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.Instruments;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.alchemy.PotionContents;
import net.minecraft.world.item.component.Bees;
import net.minecraft.world.item.component.BlockItemStateProperties;
import net.minecraft.world.item.component.ChargedProjectiles;
import net.minecraft.world.item.component.FireworkExplosion;
import net.minecraft.world.item.component.Fireworks;
import net.minecraft.world.item.component.InstrumentComponent;
import net.minecraft.world.item.component.OminousBottleAmplifier;
import net.minecraft.world.item.component.SuspiciousStewEffects;
import net.minecraft.world.item.component.TooltipDisplay;
import net.minecraft.world.item.component.WrittenBookContent;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.item.enchantment.ItemEnchantments;
import net.minecraft.world.level.block.BeehiveBlock;
import net.minecraft.world.level.block.entity.BeehiveBlockEntity;
import net.minecraft.world.level.saveddata.maps.MapId;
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
        var registryContext = Item.TooltipContext.of(lookup);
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

        for (int amplifier : List.of(0, 3)) {
            ItemStack ominous = new ItemStack(Items.OMINOUS_BOTTLE);
            ominous.set(DataComponents.OMINOUS_BOTTLE_AMPLIFIER, new OminousBottleAmplifier(amplifier));
            var effect = new MobEffectInstance(MobEffects.BAD_OMEN, OminousBottleAmplifier.EFFECT_DURATION, amplifier);
            Component expected = Component.translatable("potion.withDuration",
                    PotionContents.getPotionDescription(MobEffects.BAD_OMEN, amplifier),
                    MobEffectUtil.formatDuration(effect, 1.0f, context.tickRate()))
                    .withStyle(MobEffects.BAD_OMEN.value().getCategory().getTooltipFormatting());
            var lines = SelectedItemDetails.lines(ominous, context);
            check(lines.size() == 1 && lines.getFirst().equals(expected),
                    "Ominous bottle shows Bad Omen level and duration");
        }

        check(!SelectedItemDetails.lines(new ItemStack(Items.MUSIC_DISC_CAT), registryContext).isEmpty(),
                "Music disc shows track description");
        check(!SelectedItemDetails.lines(new ItemStack(Items.DISC_FRAGMENT_5), context).isEmpty(),
                "Disc fragment shows track description");

        ItemStack horn = new ItemStack(Items.GOAT_HORN);
        horn.set(DataComponents.INSTRUMENT, new InstrumentComponent(
                lookup.lookupOrThrow(Registries.INSTRUMENT).getOrThrow(Instruments.PONDER_GOAT_HORN)));
        check(!SelectedItemDetails.lines(horn, registryContext).isEmpty(), "Goat horn shows instrument description");

        FireworkExplosion explosion = new FireworkExplosion(
                FireworkExplosion.Shape.SMALL_BALL, IntList.of(0xFFFFFF), IntList.of(), false, false);
        ItemStack rocket = new ItemStack(Items.FIREWORK_ROCKET);
        rocket.set(DataComponents.FIREWORKS, new Fireworks(2, List.of(explosion)));
        check(!SelectedItemDetails.lines(rocket, context).isEmpty(),
                "Firework rocket shows flight duration and explosion");
        ItemStack star = new ItemStack(Items.FIREWORK_STAR);
        star.set(DataComponents.FIREWORK_EXPLOSION, explosion);
        check(!SelectedItemDetails.lines(star, context).isEmpty(), "Firework star shows explosion details");

        ItemStack map = new ItemStack(Items.FILLED_MAP);
        map.set(DataComponents.MAP_ID, new MapId(42));
        check(!SelectedItemDetails.lines(map, context).isEmpty(), "Filled map shows map details");

        ItemStack writtenBook = new ItemStack(Items.WRITTEN_BOOK);
        writtenBook.set(DataComponents.WRITTEN_BOOK_CONTENT,
                new WrittenBookContent(Filterable.passThrough("Notes"), "Yumeka", 0, List.of(), true));
        check(!SelectedItemDetails.lines(writtenBook, context).isEmpty(), "Written book shows author and generation");

        ItemStack tropicalFish = new ItemStack(Items.TROPICAL_FISH_BUCKET);
        tropicalFish.set(DataComponents.TROPICAL_FISH_PATTERN, TropicalFish.Pattern.KOB);
        tropicalFish.set(DataComponents.TROPICAL_FISH_BASE_COLOR, DyeColor.ORANGE);
        tropicalFish.set(DataComponents.TROPICAL_FISH_PATTERN_COLOR, DyeColor.WHITE);
        check(!SelectedItemDetails.lines(tropicalFish, context).isEmpty(), "Tropical fish bucket shows variant");

        ItemStack crossbow = new ItemStack(Items.CROSSBOW);
        check(SelectedItemDetails.lines(crossbow, context).isEmpty(), "Uncharged crossbow adds no details");
        crossbow.set(DataComponents.CHARGED_PROJECTILES, ChargedProjectiles.ofNonEmpty(List.of(new ItemStack(Items.ARROW))));
        check(!SelectedItemDetails.lines(crossbow, context).isEmpty(), "Charged crossbow shows projectile");

        ItemStack beehive = new ItemStack(Items.BEEHIVE);
        beehive.set(DataComponents.BEES, new Bees(List.of(BeehiveBlockEntity.Occupant.create(0))));
        beehive.set(DataComponents.BLOCK_STATE,
                new BlockItemStateProperties(Map.of(BeehiveBlock.HONEY_LEVEL.getName(), "5")));
        check(SelectedItemDetails.lines(beehive, context).size() == 2,
                "Beehive shows bee count and honey level");

        check(SelectedItemDetails.lines(new ItemStack(Items.PAINTING), context).isEmpty(),
                "Random painting adds no details in survival");
        ItemStack painting = new ItemStack(Items.PAINTING);
        painting.set(DataComponents.PAINTING_VARIANT,
                lookup.lookupOrThrow(Registries.PAINTING_VARIANT).getOrThrow(PaintingVariants.BAROQUE));
        check(!SelectedItemDetails.lines(painting, registryContext).isEmpty(), "Fixed painting shows variant details");

        ItemStack stew = new ItemStack(Items.SUSPICIOUS_STEW);
        stew.set(DataComponents.SUSPICIOUS_STEW_EFFECTS,
                new SuspiciousStewEffects(List.of(new SuspiciousStewEffects.Entry(MobEffects.POISON, 100))));
        check(SelectedItemDetails.lines(stew, context).isEmpty(), "Suspicious stew keeps hidden effects concealed");
        check(SelectedItemDetails.lines(new ItemStack(Items.NETHERITE_UPGRADE_SMITHING_TEMPLATE), context).isEmpty(),
                "Smithing template omits verbose instructions");

        ItemStack hiddenEnchant = enchantedSword.copy();
        hiddenEnchant.set(DataComponents.TOOLTIP_DISPLAY,
                TooltipDisplay.DEFAULT.withHidden(DataComponents.ENCHANTMENTS, true));
        check(SelectedItemDetails.lines(hiddenEnchant, context).isEmpty(),
                "TooltipDisplay hides suppressed component details");
        ItemStack hiddenTooltip = enchantedSword.copy();
        //? if >=26.4 {
        hiddenTooltip.set(DataComponents.TOOLTIP_DISPLAY, new TooltipDisplay(false, true, new LinkedHashSet<>()));
        //?} else {
        /*hiddenTooltip.set(DataComponents.TOOLTIP_DISPLAY, new TooltipDisplay(true, new LinkedHashSet<>()));
        *///?}
        check(SelectedItemDetails.lines(hiddenTooltip, context).isEmpty(),
                "TooltipDisplay hideTooltip suppresses all details");
    }
}
