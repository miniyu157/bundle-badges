package dev.bundlebadges.client;

import dev.bundlebadges.BundleBadges;
import dev.bundlebadges.badge.BadgeData;
import dev.bundlebadges.badge.BadgeTarget;
import dev.bundlebadges.client.config.ClientConfig;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.item.v1.ItemTooltipCallback;
import net.fabricmc.fabric.api.client.rendering.v1.ExtractItemDecorationsCallback;
import net.minecraft.network.chat.Component;

public final class BundleBadgesClient implements ClientModInitializer {
    @Override
    public void onInitializeClient() {
        ClientConfig.load();
        KeyBindings.initialize();
        ScreenErrorMessage.initialize();
        BadgeInput.initialize();
        WorldBadgeInput.initialize();
        BundleKeyActions.initialize();
        ExtractItemDecorationsCallback.EVENT.register((graphics, font, stack, x, y) -> {
            var badge = stack.get(BadgeData.COMPONENT);
            if (!BadgeTarget.is(stack) || badge == null) {
                return;
            }
            var pose = graphics.pose();
            pose.pushMatrix();
            try {
                pose.translate(x, y);
                pose.scale(0.5f, 0.5f);
                graphics.item(badge.create(), 0, 0);
            } finally {
                pose.popMatrix();
            }
        });
        ItemTooltipCallback.EVENT.register((stack, context, flag, lines) -> {
            var badge = stack.get(BadgeData.COMPONENT);
            if (BadgeTarget.is(stack) && badge != null) {
                BadgeTooltip.appendBadgeLine(lines, stack,
                        Component.translatable("bundle_badges.tooltip.badge", badge.create().getHoverName()),
                        flag.isAdvanced());
            }
        });
        BundleBadges.LOGGER.info("Bundle Badges client initialized");
    }
}
