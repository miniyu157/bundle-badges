package dev.bundlebadges;

import dev.bundlebadges.badge.BadgeData;
import dev.bundlebadges.badge.ShulkerBadgeDrops;
import dev.bundlebadges.network.BadgeNetworking;
import dev.bundlebadges.network.GatherNetworking;
import dev.bundlebadges.network.SortNetworking;
import dev.bundlebadges.network.WorldBadgeNetworking;
import net.fabricmc.api.ModInitializer;
import net.minecraft.resources.Identifier;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public final class BundleBadges implements ModInitializer {
    public static final String MOD_ID = "bundle_badges";
    public static final Logger LOGGER = LoggerFactory.getLogger(MOD_ID);

    public static Identifier id(String path) {
        return Identifier.fromNamespaceAndPath(MOD_ID, path);
    }

    @Override
    public void onInitialize() {
        BadgeData.initialize();
        BadgeNetworking.initialize();
        WorldBadgeNetworking.initialize();
        SortNetworking.initialize();
        GatherNetworking.initialize();
        ShulkerBadgeDrops.initialize();
        LOGGER.info("Bundle Badges initialized");
    }
}
