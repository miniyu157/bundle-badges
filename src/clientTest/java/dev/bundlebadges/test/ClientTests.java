package dev.bundlebadges.test;

import dev.bundlebadges.client.BadgeTooltipTest;
import dev.bundlebadges.client.BundleKeyActionsTest;
import dev.bundlebadges.client.config.BuildInfoTest;
import dev.bundlebadges.client.config.ClientConfigTest;
import dev.bundlebadges.client.preview.BundleWeightHintsTest;
import dev.bundlebadges.client.preview.SelectedItemDetailsTest;
import dev.bundlebadges.client.shulker.ShulkerBadgeLayoutTest;

public final class ClientTests {
    private ClientTests() {
    }

    public static void main(String[] args) throws Exception {
        TestSupport.bootstrapGame();
        TestSupport.runSuite("Build information", BuildInfoTest::run);
        TestSupport.runSuite("Selected item detail", SelectedItemDetailsTest::run);
        TestSupport.runSuite("Bundle weight hint", BundleWeightHintsTest::run);
        TestSupport.runSuite("Client config", ClientConfigTest::run);
        TestSupport.runSuite("Bundle key chords", BundleKeyActionsTest::run);
        TestSupport.runSuite("Badge tooltip", BadgeTooltipTest::run);
        TestSupport.runSuite("Shulker badge layout", ShulkerBadgeLayoutTest::run);
    }
}
