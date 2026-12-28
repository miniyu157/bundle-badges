package dev.bundlebadges.client.compat;

import dev.bundlebadges.BundleBadges;
import java.lang.reflect.Method;
import java.util.function.Consumer;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.TooltipDisplay;

/**
 * Reads ability description tooltip lines from Artifacts. The API is accessed reflectively so that the mod is not
 * needed to build or run Bundle Badges.
 */
public final class ArtifactsCompat {
    private static Method addAbilityDescriptions;
    private static boolean unavailable;

    private ArtifactsCompat() {
    }

    /**
     * Appends Artifacts' ability description lines for {@code stack} to {@code out}. Passing {@code null} for the
     * player omits toggle-key prompt lines while preserving ability descriptions, lore, broken/cosmetic notices,
     * {@link TooltipDisplay} visibility checks, and Artifacts' own {@code showTooltips} client setting.
     */
    public static void appendAbilityDescriptions(ItemStack stack, Item.TooltipContext context,
                                                 TooltipDisplay display, Consumer<Component> out) {
        Method method = api();
        if (method == null) {
            return;
        }
        try {
            method.invoke(null, out, stack, context, display, TooltipFlag.NORMAL, null);
        } catch (ReflectiveOperationException | RuntimeException exception) {
            disable(exception);
        }
    }

    private static Method api() {
        if (addAbilityDescriptions != null || unavailable) {
            return addAbilityDescriptions;
        }
        if (!FabricLoader.getInstance().isModLoaded("artifacts")) {
            unavailable = true;
            return null;
        }
        try {
            Class<?> helper = Class.forName("artifacts.util.TooltipHelper");
            addAbilityDescriptions = helper.getMethod("addAbilityDescriptions", Consumer.class, ItemStack.class,
                    Item.TooltipContext.class, TooltipDisplay.class, TooltipFlag.class, Player.class);
        } catch (ReflectiveOperationException | RuntimeException exception) {
            disable(exception);
        }
        return addAbilityDescriptions;
    }

    private static void disable(Exception exception) {
        addAbilityDescriptions = null;
        unavailable = true;
        BundleBadges.LOGGER.warn("Cannot read item descriptions from Artifacts; skipping Artifacts hover details",
                exception);
    }
}
