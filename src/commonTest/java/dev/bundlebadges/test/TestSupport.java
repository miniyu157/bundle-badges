package dev.bundlebadges.test;

import dev.bundlebadges.badge.BadgeData;
import net.minecraft.SharedConstants;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.data.registries.VanillaRegistries;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.item.ItemStack;

public final class TestSupport {
    private static int assertions;

    @FunctionalInterface
    public interface Suite {
        void run() throws Exception;
    }

    private TestSupport() {
    }

    public static void bootstrapGame() throws ReflectiveOperationException {
        SharedConstants.tryDetectVersion();
        // Fabric normally registers mod components during bootstrap, before registries freeze.
        var bootstrapped = Bootstrap.class.getDeclaredField("isBootstrapped");
        bootstrapped.setAccessible(true);
        bootstrapped.setBoolean(null, true);
        try {
            BadgeData.initialize();
        } finally {
            bootstrapped.setBoolean(null, false);
        }
        Bootstrap.bootStrap();
        //? if >=26.3 {
        var lookup = VanillaRegistries.createWorldLookup();
        //?} else {
        /*var lookup = VanillaRegistries.createLookup();
        *///?}
        BuiltInRegistries.DATA_COMPONENT_INITIALIZERS.build(lookup).forEach(initializer -> initializer.apply());
    }

    public static void runSuite(String name, Suite suite) throws Exception {
        int before = assertions;
        suite.run();
        System.out.println(name + " tests passed: " + (assertions - before) + " assertions");
    }

    public static void check(boolean value, String message) {
        assertions++;
        if (!value) {
            throw new AssertionError(message);
        }
    }

    public static void same(ItemStack actual, ItemStack expected, String message) {
        check(ItemStack.matches(actual, expected), message);
    }
}
