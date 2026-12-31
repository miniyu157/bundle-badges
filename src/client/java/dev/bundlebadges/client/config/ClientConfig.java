package dev.bundlebadges.client.config;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import com.google.gson.JsonParser;
import dev.bundlebadges.BundleBadges;
import net.fabricmc.loader.api.FabricLoader;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;

public final class ClientConfig {
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static boolean badges = true;
    private static boolean worldShulkerBadges = true;
    private static boolean shulkerBadgeOnLid = false;
    private static boolean bundleSorting = true;
    private static boolean bundleGathering = true;
    private static boolean ignoreDurability = true;
    private static boolean selectedItemDetails = true;
    private static boolean bundleWeightHints = true;
    private static boolean saveAllowed = true;

    private ClientConfig() {
    }

    public static void load() {
        load(configPath());
    }

    static void load(Path path) {
        resetToDefaults();
        saveAllowed = true;
        try (var reader = Files.newBufferedReader(path, StandardCharsets.UTF_8)) {
            JsonElement root = JsonParser.parseReader(reader);
            if (!root.isJsonObject()) {
                throw new JsonParseException("Client config must be an object");
            }
            JsonObject config = root.getAsJsonObject();
            badges = readBoolean(config, "badges");
            worldShulkerBadges = readBoolean(config, "worldShulkerBadges");
            shulkerBadgeOnLid = readBoolean(config, "shulkerBadgeOnLid", false);
            bundleSorting = readBoolean(config, "bundleSorting");
            bundleGathering = readBoolean(config, "bundleGathering");
            ignoreDurability = readBoolean(config, "ignoreDurability");
            selectedItemDetails = readBoolean(config, "selectedItemDetails");
            bundleWeightHints = readBoolean(config, "bundleWeightHints");
        } catch (NoSuchFileException exception) {
            // A missing file uses the defaults until the first change.
        } catch (IOException | RuntimeException exception) {
            resetToDefaults();
            saveAllowed = false;
            BundleBadges.LOGGER.error("Failed to load client config {}; keeping defaults and preserving the file", path, exception);
        }
    }

    private static void resetToDefaults() {
        badges = true;
        worldShulkerBadges = true;
        shulkerBadgeOnLid = false;
        bundleSorting = true;
        bundleGathering = true;
        ignoreDurability = true;
        selectedItemDetails = true;
        bundleWeightHints = true;
    }

    private static boolean readBoolean(JsonObject config, String key) {
        return readBoolean(config, key, true);
    }

    private static boolean readBoolean(JsonObject config, String key, boolean defaultValue) {
        JsonElement value = config.get(key);
        if (value == null) {
            return defaultValue;
        }
        if (!value.isJsonPrimitive() || !value.getAsJsonPrimitive().isBoolean()) {
            throw new JsonParseException(key + " must be a boolean");
        }
        return value.getAsBoolean();
    }

    public static boolean badgesEnabled() {
        return badges;
    }

    public static void setBadgesEnabled(boolean enabled) {
        badges = enabled;
        save();
    }

    public static boolean worldShulkerBadgesEnabled() {
        return worldShulkerBadges;
    }

    public static void setWorldShulkerBadgesEnabled(boolean enabled) {
        worldShulkerBadges = enabled;
        save();
    }

    public static boolean shulkerBadgeOnLid() {
        return shulkerBadgeOnLid;
    }

    public static void setShulkerBadgeOnLid(boolean enabled) {
        shulkerBadgeOnLid = enabled;
        save();
    }

    public static boolean bundleSortingEnabled() {
        return bundleSorting;
    }

    public static void setBundleSortingEnabled(boolean enabled) {
        bundleSorting = enabled;
        save();
    }

    public static boolean bundleGatheringEnabled() {
        return bundleGathering;
    }

    public static void setBundleGatheringEnabled(boolean enabled) {
        bundleGathering = enabled;
        save();
    }

    public static boolean ignoreDurability() {
        return ignoreDurability;
    }

    public static void setIgnoreDurability(boolean enabled) {
        ignoreDurability = enabled;
        save();
    }

    public static boolean selectedItemDetailsEnabled() {
        return selectedItemDetails;
    }

    public static void setSelectedItemDetailsEnabled(boolean enabled) {
        selectedItemDetails = enabled;
        save();
    }

    public static boolean bundleWeightHintsEnabled() {
        return bundleWeightHints;
    }

    public static void setBundleWeightHintsEnabled(boolean enabled) {
        bundleWeightHints = enabled;
        save();
    }

    private static Path configPath() {
        return FabricLoader.getInstance().getConfigDir().resolve("bundle_badges.json");
    }

    private static void save() {
        save(configPath());
    }

    static void save(Path path) {
        if (!saveAllowed) {
            return;
        }
        JsonObject config = new JsonObject();
        config.addProperty("badges", badges);
        config.addProperty("worldShulkerBadges", worldShulkerBadges);
        config.addProperty("shulkerBadgeOnLid", shulkerBadgeOnLid);
        config.addProperty("bundleSorting", bundleSorting);
        config.addProperty("bundleGathering", bundleGathering);
        config.addProperty("ignoreDurability", ignoreDurability);
        config.addProperty("selectedItemDetails", selectedItemDetails);
        config.addProperty("bundleWeightHints", bundleWeightHints);
        try {
            Files.createDirectories(path.getParent());
            try (var writer = Files.newBufferedWriter(path, StandardCharsets.UTF_8)) {
                GSON.toJson(config, writer);
                writer.append('\n');
            }
        } catch (IOException | RuntimeException exception) {
            BundleBadges.LOGGER.error("Failed to save client config {}", path, exception);
        }
    }
}
