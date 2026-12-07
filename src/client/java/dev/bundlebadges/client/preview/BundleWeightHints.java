package dev.bundlebadges.client.preview;

import dev.bundlebadges.bundle.BundleStacks;
import dev.bundlebadges.client.config.ClientConfig;
import java.util.Optional;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import org.apache.commons.lang3.math.Fraction;

/**
 * Marks bundle entries whose items each weigh more than an item that stacks to 64, which is counted as ×1. Such items
 * fill a bundle faster than their count suggests.
 */
public final class BundleWeightHints {
    private static final Fraction REGULAR_WEIGHT = Fraction.getFraction(1, 64);

    public enum Level {
        REGULAR(null, 0),
        HEAVY(ChatFormatting.GOLD, 0x80FFAA00),
        /** One item fills a vanilla bundle. */
        WHOLE_BUNDLE(ChatFormatting.RED, 0x80FF5555);

        private final ChatFormatting format;
        private final int slotColor;

        Level(ChatFormatting format, int slotColor) {
            this.format = format;
            this.slotColor = slotColor;
        }
    }

    private BundleWeightHints() {
    }

    public static Level level(ItemStack stack) {
        Fraction unit = BundleStacks.unitWeight(stack);
        if (unit == null || unit.compareTo(REGULAR_WEIGHT) <= 0) {
            return Level.REGULAR;
        }
        return unit.compareTo(Fraction.ONE) < 0 ? Level.HEAVY : Level.WHOLE_BUNDLE;
    }

    /**
     * The weight of the selected entry, as its multiple of a regular item and its share of {@code capacity}. Empty for
     * regular items.
     */
    public static Optional<Component> line(ItemStack stack, Fraction capacity) {
        Level level = level(stack);
        if (level == Level.REGULAR) {
            return Optional.empty();
        }
        Fraction unit = BundleStacks.unitWeight(stack);
        Component multiple = Component.literal("×" + number(unit.divideBy(REGULAR_WEIGHT).doubleValue()))
                .withStyle(level.format);
        String share = number(unit.doubleValue() * stack.getCount() / capacity.doubleValue() * 100) + "%";
        String key = stack.getCount() == 1 ? "bundle_badges.preview.weight.single" : "bundle_badges.preview.weight";
        return Optional.of(Component.translatable(key, multiple, share).withStyle(ChatFormatting.GRAY));
    }

    /** Tints the slot background behind an item drawn at {@code x}, {@code y}. */
    public static void tintSlot(GuiGraphicsExtractor graphics, ItemStack stack, int x, int y) {
        if (!ClientConfig.bundleWeightHintsEnabled()) {
            return;
        }
        int color = level(stack).slotColor;
        if (color == 0) {
            return;
        }
        // The slot background extends one pixel around the item, without its corners.
        graphics.fill(x, y - 1, x + 16, y + 17, color);
        graphics.fill(x - 1, y, x, y + 16, color);
        graphics.fill(x + 16, y, x + 17, y + 16, color);
    }

    /** Rounds to one decimal place, leaving out a zero fraction. */
    static String number(double value) {
        double rounded = Math.round(value * 10) / 10.0;
        return rounded == Math.rint(rounded) ? Long.toString((long) rounded) : Double.toString(rounded);
    }
}
