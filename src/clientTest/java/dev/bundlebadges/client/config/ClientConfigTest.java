package dev.bundlebadges.client.config;

import static dev.bundlebadges.test.TestSupport.check;

import com.google.gson.JsonParser;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

public final class ClientConfigTest {
    private ClientConfigTest() {
    }

    public static void run() throws IOException {
        Path directory = Files.createTempDirectory(Files.createDirectories(Path.of("build")), "client-config-test-");
        Path path = directory.resolve("bundle_badges.json");
        try {
            ClientConfig.load(path);
            check(allEnabled(), "Missing config enables all features");
            Files.writeString(path, "{\"selectedItemDetails\":false}");
            ClientConfig.load(path);
            check(optionsMatch(true, true, true, false, true, true), "Absent fields default to enabled without changing saved choices");
            ClientConfig.save(path);
            var saved = JsonParser.parseString(Files.readString(path)).getAsJsonObject();
            check(saved.get("badges").getAsBoolean() && saved.get("bundleSorting").getAsBoolean()
                            && saved.get("bundleGathering").getAsBoolean()
                            && saved.get("ignoreDurability").getAsBoolean()
                            && !saved.get("selectedItemDetails").getAsBoolean()
                            && saved.get("bundleWeightHints").getAsBoolean(),
                    "Saving writes every option");
            // Verify all-false and each single-option toggle independently survive save/reload.
            for (int bit = -1; bit < 6; bit++) {
                boolean badges = bit == 0;
                boolean sorting = bit == 1;
                boolean gathering = bit == 2;
                boolean details = bit == 3;
                boolean weightHints = bit == 4;
                boolean ignoreDurability = bit == 5;
                Files.writeString(path, "{\"badges\":" + badges + ",\"bundleSorting\":" + sorting
                        + ",\"bundleGathering\":" + gathering + ",\"selectedItemDetails\":" + details
                        + ",\"bundleWeightHints\":" + weightHints
                        + ",\"ignoreDurability\":" + ignoreDurability + "}");
                ClientConfig.load(path);
                check(optionsMatch(badges, sorting, gathering, details, weightHints, ignoreDurability),
                        "Each option loads independently");
                ClientConfig.save(path);
                ClientConfig.load(path);
                check(optionsMatch(badges, sorting, gathering, details, weightHints, ignoreDurability),
                        "Each option survives save and reload");
            }
            for (String invalid : new String[]{"{", "[]", "{\"badges\":\"false\"}",
                    "{\"badges\":false,\"bundleSorting\":0,\"selectedItemDetails\":0}"}) {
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
        return optionsMatch(true, true, true, true, true, true);
    }

    private static boolean optionsMatch(boolean badges, boolean sorting, boolean gathering, boolean details,
                                        boolean weightHints, boolean ignoreDurability) {
        return ClientConfig.badgesEnabled() == badges && ClientConfig.bundleSortingEnabled() == sorting
                && ClientConfig.bundleGatheringEnabled() == gathering
                && ClientConfig.selectedItemDetailsEnabled() == details
                && ClientConfig.bundleWeightHintsEnabled() == weightHints
                && ClientConfig.ignoreDurability() == ignoreDurability;
    }
}
