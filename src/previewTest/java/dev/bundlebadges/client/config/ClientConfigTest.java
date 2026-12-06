package dev.bundlebadges.client.config;

import com.google.gson.JsonParser;
import dev.bundlebadges.badge.BadgeTarget;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

public final class ClientConfigTest {
    private static int assertions;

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
                            && !ClientConfig.selectedItemDetailsEnabled(),
                    "Legacy config preserves details choice and enables both badge types");
            Files.writeString(path, "{\"bundleBadges\":false,\"selectedItemDetails\":false}");
            ClientConfig.load(path);
            check(!ClientConfig.bundleBadgesEnabled() && ClientConfig.shulkerBadgesEnabled()
                            && !ClientConfig.selectedItemDetailsEnabled(),
                    "Two-option config defaults shulker badges on without changing old choices");
            ClientConfig.save(path);
            var migrated = JsonParser.parseString(Files.readString(path)).getAsJsonObject();
            check(!migrated.get("bundleBadges").getAsBoolean() && migrated.get("shulkerBadges").getAsBoolean()
                            && !migrated.get("selectedItemDetails").getAsBoolean(),
                    "Saving persists the migrated shulker preference");
            for (boolean badges : new boolean[]{false, true}) {
                for (boolean shulkers : new boolean[]{false, true}) {
                    for (boolean details : new boolean[]{false, true}) {
                        Files.writeString(path, "{\"bundleBadges\":" + badges + ",\"shulkerBadges\":" + shulkers
                                + ",\"selectedItemDetails\":" + details + "}");
                        ClientConfig.load(path);
                        check(optionsMatch(badges, shulkers, details), "Three options load independently");
                        check(ClientConfig.badgeEditingEnabled(BadgeTarget.BUNDLE) == badges
                                        && ClientConfig.badgeEditingEnabled(BadgeTarget.SHULKER_BOX) == shulkers,
                                "Each target uses its own preference");
                        ClientConfig.save(path);
                        ClientConfig.load(path);
                        check(optionsMatch(badges, shulkers, details), "All option combinations survive reload");
                    }
                }
            }
            for (String invalid : new String[]{"{", "[]", "{\"shulkerBadges\":\"false\"}",
                    "{\"bundleBadges\":false,\"shulkerBadges\":false,\"selectedItemDetails\":0}"}) {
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
            System.out.println("Client config tests passed: " + assertions + " assertions");
        } finally {
            Files.deleteIfExists(path);
            Files.deleteIfExists(directory);
        }
    }

    private static boolean allEnabled() {
        return optionsMatch(true, true, true);
    }

    private static boolean optionsMatch(boolean badges, boolean shulkers, boolean details) {
        return ClientConfig.bundleBadgesEnabled() == badges && ClientConfig.shulkerBadgesEnabled() == shulkers
                && ClientConfig.selectedItemDetailsEnabled() == details;
    }

    private static void check(boolean condition, String message) {
        assertions++;
        if (!condition) {
            throw new AssertionError(message);
        }
    }
}
