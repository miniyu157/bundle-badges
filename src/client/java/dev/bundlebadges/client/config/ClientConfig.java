package dev.bundlebadges.client.config;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import com.google.gson.JsonParser;
import dev.bundlebadges.BundleBadges;
import dev.bundlebadges.badge.BadgeTarget;
import net.fabricmc.loader.api.FabricLoader;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;

public final class ClientConfig {
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static boolean bundleBadges = true;
    private static boolean shulkerBadges = true;
    private static boolean bundleSorting = true;
    private static boolean selectedItemDetails = true;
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
            bundleBadges = readBoolean(config, "bundleBadges");
            shulkerBadges = readBoolean(config, "shulkerBadges");
            bundleSorting = readBoolean(config, "bundleSorting");
            selectedItemDetails = readBoolean(config, "selectedItemDetails");
        } catch (NoSuchFileException exception) {
            // A missing file uses the defaults until the first change.
        } catch (IOException | RuntimeException exception) {
            resetToDefaults();
            saveAllowed = false;
            BundleBadges.LOGGER.error("Failed to load client config {}; keeping defaults and preserving the file", path, exception);
        }
    }

    private static void resetToDefaults() {
        bundleBadges = true;
        shulkerBadges = true;
        bundleSorting = true;
        selectedItemDetails = true;
    }

    private static boolean readBoolean(JsonObject config, String key) {
        JsonElement value = config.get(key);
        if (value == null) {
            return true;
        }
        if (!value.isJsonPrimitive() || !value.getAsJsonPrimitive().isBoolean()) {
            throw new JsonParseException(key + " must be a boolean");
        }
        return value.getAsBoolean();
    }

    public static boolean bundleBadgesEnabled() {
        return bundleBadges;
    }

    public static void setBundleBadgesEnabled(boolean enabled) {
        bundleBadges = enabled;
        save();
    }

    public static boolean shulkerBadgesEnabled() {
        return shulkerBadges;
    }

    public static void setShulkerBadgesEnabled(boolean enabled) {
        shulkerBadges = enabled;
        save();
    }

    public static boolean bundleSortingEnabled() {
        return bundleSorting;
    }

    public static void setBundleSortingEnabled(boolean enabled) {
        bundleSorting = enabled;
        save();
    }

    public static boolean badgeEditingEnabled(BadgeTarget target) {
        return switch (target) {
            case BUNDLE -> bundleBadges;
            case SHULKER_BOX -> shulkerBadges;
        };
    }

    public static boolean selectedItemDetailsEnabled() {
        return selectedItemDetails;
    }

    public static void setSelectedItemDetailsEnabled(boolean enabled) {
        selectedItemDetails = enabled;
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
        config.addProperty("bundleBadges", bundleBadges);
        config.addProperty("shulkerBadges", shulkerBadges);
        config.addProperty("bundleSorting", bundleSorting);
        config.addProperty("selectedItemDetails", selectedItemDetails);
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
