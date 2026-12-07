package dev.bundlebadges.test;

import dev.bundlebadges.client.config.ClientConfigTest;
import dev.bundlebadges.client.preview.SelectedItemDetailsTest;

public final class ClientTests {
    private ClientTests() {
    }

    public static void main(String[] args) throws Exception {
        TestSupport.bootstrapGame();
        TestSupport.runSuite("Selected item detail", SelectedItemDetailsTest::run);
        TestSupport.runSuite("Client config", ClientConfigTest::run);
    }
}
