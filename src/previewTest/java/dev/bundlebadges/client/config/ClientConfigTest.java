package dev.bundlebadges.client.config;

import com.google.gson.JsonParser;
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
            check(ClientConfig.bundleBadgesEnabled() && ClientConfig.selectedItemDetailsEnabled(),
                    "Missing config enables both features");
            Files.writeString(path, "{\"selectedItemDetails\":false}");
            ClientConfig.load(path);
            check(ClientConfig.bundleBadgesEnabled() && !ClientConfig.selectedItemDetailsEnabled(),
                    "Old config preserves details choice and enables badges");
            ClientConfig.save(path);
            var migrated = JsonParser.parseString(Files.readString(path)).getAsJsonObject();
            check(migrated.get("bundleBadges").getAsBoolean() && !migrated.get("selectedItemDetails").getAsBoolean(),
                    "Saving writes both options without changing migrated values");
            for (boolean badges : new boolean[]{false, true}) {
                for (boolean details : new boolean[]{false, true}) {
                    Files.writeString(path, "{\"bundleBadges\":" + badges + ",\"selectedItemDetails\":" + details + "}");
                    ClientConfig.load(path);
                    check(ClientConfig.bundleBadgesEnabled() == badges && ClientConfig.selectedItemDetailsEnabled() == details,
                            "Each option loads independently");
                    ClientConfig.save(path);
                    ClientConfig.load(path);
                    check(ClientConfig.bundleBadgesEnabled() == badges && ClientConfig.selectedItemDetailsEnabled() == details,
                            "Each option survives save and reload");
                }
            }
            Files.writeString(path, "{}");
            ClientConfig.load(path);
            check(ClientConfig.bundleBadgesEnabled() && ClientConfig.selectedItemDetailsEnabled(),
                    "Absent option fields default to enabled");
            System.out.println("Client config tests passed: 12 assertions");
        } finally {
            Files.deleteIfExists(path);
            Files.deleteIfExists(directory);
        }
    }

    private static void check(boolean condition, String message) {
        if (!condition) {
            throw new AssertionError(message);
        }
    }
}
