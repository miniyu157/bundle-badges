package dev.bundlebadges.client;

import com.mojang.blaze3d.platform.InputConstants;
import dev.bundlebadges.BundleBadges;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.minecraft.client.KeyMapping;

public final class KeyBindings {
    private static final KeyMapping.Category CATEGORY = KeyMapping.Category.register(BundleBadges.id("main"));
    public static final KeyMapping EDIT_BADGE = KeyMappingHelper.registerKeyMapping(
            new KeyMapping("key.bundle_badges.edit", InputConstants.KEY_LALT, CATEGORY));
    public static final KeyMapping SORT_BUNDLE = KeyMappingHelper.registerKeyMapping(
            new KeyMapping("key.bundle_badges.sort", InputConstants.KEY_R, CATEGORY));
    public static final KeyMapping GATHER_BUNDLE = KeyMappingHelper.registerKeyMapping(
            new KeyMapping("key.bundle_badges.gather", InputConstants.KEY_G, CATEGORY));

    private KeyBindings() {
    }

    static void initialize() {
    }
}
