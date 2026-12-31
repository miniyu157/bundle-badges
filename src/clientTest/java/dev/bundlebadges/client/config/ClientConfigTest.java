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
            check(allDefaults(), "Missing config restores all defaults");
            Files.writeString(path, "{\"selectedItemDetails\":false}");
            ClientConfig.load(path);
            check(optionsMatch(true, true, false, true, true, false, true, true), "Absent fields default without changing saved choices");
            ClientConfig.save(path);
            var saved = JsonParser.parseString(Files.readString(path)).getAsJsonObject();
            check(saved.get("badges").getAsBoolean()
                            && saved.get("worldShulkerBadges").getAsBoolean()
                            && !saved.get("shulkerBadgeOnLid").getAsBoolean()
                            && saved.get("bundleSorting").getAsBoolean()
                            && saved.get("bundleGathering").getAsBoolean()
                            && saved.get("ignoreDurability").getAsBoolean()
                            && !saved.get("selectedItemDetails").getAsBoolean()
                            && saved.get("bundleWeightHints").getAsBoolean(),
                    "Saving writes every option");
            // Verify all-false and each single-option toggle independently survive save/reload.
            for (int bit = -1; bit < 8; bit++) {
                boolean badges = bit == 0;
                boolean worldShulkerBadges = bit == 1;
                boolean shulkerBadgeOnLid = bit == 2;
                boolean sorting = bit == 3;
                boolean gathering = bit == 4;
                boolean details = bit == 5;
                boolean weightHints = bit == 6;
                boolean ignoreDurability = bit == 7;
                Files.writeString(path, "{\"badges\":" + badges
                        + ",\"worldShulkerBadges\":" + worldShulkerBadges
                        + ",\"shulkerBadgeOnLid\":" + shulkerBadgeOnLid
                        + ",\"bundleSorting\":" + sorting
                        + ",\"bundleGathering\":" + gathering + ",\"selectedItemDetails\":" + details
                        + ",\"bundleWeightHints\":" + weightHints
                        + ",\"ignoreDurability\":" + ignoreDurability + "}");
                ClientConfig.load(path);
                check(optionsMatch(badges, worldShulkerBadges, shulkerBadgeOnLid, sorting, gathering, details, weightHints, ignoreDurability),
                        "Each option loads independently");
                ClientConfig.save(path);
                ClientConfig.load(path);
                check(optionsMatch(badges, worldShulkerBadges, shulkerBadgeOnLid, sorting, gathering, details, weightHints, ignoreDurability),
                        "Each option survives save and reload");
            }
            for (String invalid : new String[]{"{", "[]", "{\"badges\":\"false\"}",
                    "{\"worldShulkerBadges\":1}",
                    "{\"shulkerBadgeOnLid\":\"true\"}",
                    "{\"badges\":false,\"bundleSorting\":0,\"selectedItemDetails\":0}"}) {
                Files.writeString(path, invalid);
                ClientConfig.load(path);
                check(allDefaults(), "Invalid config restores all defaults");
                ClientConfig.save(path);
                check(Files.readString(path).equals(invalid), "Invalid config is not overwritten");
            }
            Files.writeString(path, "{}");
            ClientConfig.load(path);
            check(allDefaults(), "Absent fields restore defaults");
            ClientConfig.save(path);
            ClientConfig.load(path);
            check(allDefaults(), "Defaults can be saved after repairing a malformed config");
        } finally {
            Files.deleteIfExists(path);
            Files.deleteIfExists(directory);
        }
    }

    private static boolean allDefaults() {
        return optionsMatch(true, true, false, true, true, true, true, true);
    }

    private static boolean optionsMatch(boolean badges, boolean worldShulkerBadges, boolean shulkerBadgeOnLid,
                                        boolean sorting, boolean gathering, boolean details, boolean weightHints,
                                        boolean ignoreDurability) {
        return ClientConfig.badgesEnabled() == badges
                && ClientConfig.worldShulkerBadgesEnabled() == worldShulkerBadges
                && ClientConfig.shulkerBadgeOnLid() == shulkerBadgeOnLid
                && ClientConfig.bundleSortingEnabled() == sorting
                && ClientConfig.bundleGatheringEnabled() == gathering
                && ClientConfig.selectedItemDetailsEnabled() == details
                && ClientConfig.bundleWeightHintsEnabled() == weightHints
                && ClientConfig.ignoreDurability() == ignoreDurability;
    }
}
