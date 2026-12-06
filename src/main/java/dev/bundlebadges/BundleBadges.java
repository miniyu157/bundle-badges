package dev.bundlebadges;

import dev.bundlebadges.badge.BadgeData;
import dev.bundlebadges.badge.ShulkerBadgeDrops;
import dev.bundlebadges.network.BadgeNetworking;
import net.fabricmc.api.ModInitializer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public final class BundleBadges implements ModInitializer {
    public static final String MOD_ID = "bundle_badges";
    public static final Logger LOGGER = LoggerFactory.getLogger(MOD_ID);

    @Override
    public void onInitialize() {
        BadgeData.initialize();
        BadgeNetworking.initialize();
        ShulkerBadgeDrops.initialize();
        LOGGER.info("Bundle Badges initialized");
    }
}
