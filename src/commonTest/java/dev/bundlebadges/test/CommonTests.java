package dev.bundlebadges.test;

import dev.bundlebadges.badge.BadgeExchangeTest;
import dev.bundlebadges.badge.ShulkerBadgeTest;
import dev.bundlebadges.gathering.BundleDumpingTest;
import dev.bundlebadges.gathering.BundleGatheringTest;
import dev.bundlebadges.gathering.GatherScopeTest;
import dev.bundlebadges.gathering.PortableTransferTest;
import dev.bundlebadges.sorting.BundleSortingTest;

public final class CommonTests {
    private CommonTests() {
    }

    public static void main(String[] args) throws Exception {
        TestSupport.bootstrapGame();
        TestSupport.runSuite("Badge exchange", BadgeExchangeTest::run);
        TestSupport.runSuite("Shulker badge", ShulkerBadgeTest::run);
        TestSupport.runSuite("Bundle sorting", BundleSortingTest::run);
        TestSupport.runSuite("Bundle gathering", BundleGatheringTest::run);
        TestSupport.runSuite("Bundle dumping", BundleDumpingTest::run);
        TestSupport.runSuite("Gather scope", GatherScopeTest::run);
        TestSupport.runSuite("Portable transfer", PortableTransferTest::run);
    }
}
