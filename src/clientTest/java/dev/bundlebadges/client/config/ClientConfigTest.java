package dev.bundlebadges.client.config;

import static dev.bundlebadges.test.TestSupport.check;

import com.google.gson.JsonParser;
import dev.bundlebadges.badge.BadgeTarget;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

public final class ClientConfigTest {
    private ClientConfigTest() {
    }

    public static void run() throws IOException {
        Path directory = Files.createTempDirectory(Path.of("build"), "client-config-test-");
        Path path = directory.resolve("bundle_badges.json");
        try {
            ClientConfig.load(path);
            check(allEnabled(), "Missing config enables all features");
            Files.writeString(path, "{\"selectedItemDetails\":false}");
            ClientConfig.load(path);
            check(ClientConfig.bundleBadgesEnabled() && ClientConfig.shulkerBadgesEnabled()
                            && ClientConfig.bundleSortingEnabled() && !ClientConfig.selectedItemDetailsEnabled(),
                    "Legacy config preserves details choice and enables new features");
            Files.writeString(path, "{\"bundleBadges\":false,\"selectedItemDetails\":false}");
            ClientConfig.load(path);
            check(!ClientConfig.bundleBadgesEnabled() && ClientConfig.shulkerBadgesEnabled()
                            && ClientConfig.bundleSortingEnabled() && !ClientConfig.selectedItemDetailsEnabled(),
                    "Two-option config defaults new features on without changing old choices");
            Files.writeString(path, "{\"bundleBadges\":false,\"shulkerBadges\":false,\"selectedItemDetails\":false}");
            ClientConfig.load(path);
            check(!ClientConfig.bundleBadgesEnabled() && !ClientConfig.shulkerBadgesEnabled()
                            && ClientConfig.bundleSortingEnabled() && !ClientConfig.selectedItemDetailsEnabled(),
                    "Three-option config enables sorting without changing old choices");
            ClientConfig.save(path);
            var migrated = JsonParser.parseString(Files.readString(path)).getAsJsonObject();
            check(!migrated.get("bundleBadges").getAsBoolean() && !migrated.get("shulkerBadges").getAsBoolean()
                            && migrated.get("bundleSorting").getAsBoolean()
                            && !migrated.get("selectedItemDetails").getAsBoolean(),
                    "Saving persists the migrated sorting preference");
            for (boolean badges : new boolean[]{false, true}) {
                for (boolean shulkers : new boolean[]{false, true}) {
                    for (boolean sorting : new boolean[]{false, true}) {
                        for (boolean details : new boolean[]{false, true}) {
                            Files.writeString(path, "{\"bundleBadges\":" + badges + ",\"shulkerBadges\":" + shulkers
                                    + ",\"bundleSorting\":" + sorting + ",\"selectedItemDetails\":" + details + "}");
                            ClientConfig.load(path);
                            check(optionsMatch(badges, shulkers, sorting, details), "Four options load independently");
                            check(ClientConfig.badgeEditingEnabled(BadgeTarget.BUNDLE) == badges
                                            && ClientConfig.badgeEditingEnabled(BadgeTarget.SHULKER_BOX) == shulkers,
                                    "Each target uses its own preference");
                            ClientConfig.save(path);
                            ClientConfig.load(path);
                            check(optionsMatch(badges, shulkers, sorting, details), "All option combinations survive reload");
                        }
                    }
                }
            }
            for (String invalid : new String[]{"{", "[]", "{\"shulkerBadges\":\"false\"}",
                    "{\"bundleBadges\":false,\"shulkerBadges\":false,\"bundleSorting\":0,\"selectedItemDetails\":0}"}) {
                Files.writeString(path, invalid);
                ClientConfig.load(path);
                check(allEnabled(), "Invalid config restores all defaults");
                ClientConfig.save(path);
                check(Files.readString(path).equals(invalid), "Invalid config is not overwritten");
            }
            Files.writeString(path, "{}");
            ClientConfig.load(path);
            check(allEnabled(), "Absent fields restore enabled defaults");
            ClientConfig.save(path);
            ClientConfig.load(path);
            check(allEnabled(), "Defaults can be saved after repairing a malformed config");
        } finally {
            Files.deleteIfExists(path);
            Files.deleteIfExists(directory);
        }
    }

    private static boolean allEnabled() {
        return optionsMatch(true, true, true, true);
    }

    private static boolean optionsMatch(boolean badges, boolean shulkers, boolean sorting, boolean details) {
        return ClientConfig.bundleBadgesEnabled() == badges && ClientConfig.shulkerBadgesEnabled() == shulkers
                && ClientConfig.bundleSortingEnabled() == sorting
                && ClientConfig.selectedItemDetailsEnabled() == details;
    }
}
