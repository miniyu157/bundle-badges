package dev.bundlebadges.client.config;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.bundlebadges.BundleBadges;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.Locale;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;

record BuildInfo(String baseVersion, String hash, Integer distance, boolean dirty, Instant committedAt) {
    private static final String KEY = "bundle_badges.config.build.";
    private static final DateTimeFormatter TIMESTAMP =
            DateTimeFormatter.ofPattern("uuuu-MM-dd HH:mm:ss", Locale.ROOT);

    static BuildInfo load() {
        try (var stream = BuildInfo.class.getResourceAsStream("/META-INF/bundle_badges/build-info.json")) {
            if (stream != null) {
                var json = JsonParser.parseReader(new InputStreamReader(stream, StandardCharsets.UTF_8)).getAsJsonObject();
                return parse(json);
            }
        } catch (IOException | RuntimeException exception) {
            BundleBadges.LOGGER.warn("Cannot read build information", exception);
        }
        return new BuildInfo("dev", null, null, false, null);
    }

    static BuildInfo parse(JsonObject json) {
        String version = json.get("version").getAsString();
        if (!json.has("commit")) {
            return new BuildInfo(version, null, null, false, null);
        }
        var count = json.get("commitsSinceRelease");
        return new BuildInfo(version, json.get("commit").getAsString().substring(0, 7),
                count.isJsonNull() ? null : count.getAsInt(), json.get("dirty").getAsBoolean(),
                Instant.parse(json.get("committedAt").getAsString()));
    }

    private Component commitHash() {
        return Component.literal(hash).withStyle(ChatFormatting.YELLOW);
    }

    private Component commitCount() {
        return Component.literal(distance.toString()).withStyle(ChatFormatting.GREEN);
    }

    Component version() {
        var version = Component.literal(baseVersion);
        if (hash != null && (distance == null || distance > 0)) {
            if (distance != null) {
                version.append("-").append(commitCount());
            }
            version.append("-g").append(commitHash());
        }
        if (dirty) {
            version.append("-").append(Component.literal("dirty").withStyle(ChatFormatting.RED));
        }
        return version;
    }

    Component label(ZoneId zone) {
        var label = version().copy().withStyle(ChatFormatting.GRAY);
        if (committedAt != null) {
            label.append(Component.literal(" (" + committedAt.atZone(zone).toLocalDate() + ")").withColor(0x808080));
        }
        return label;
    }

    Component details(ZoneId zone) {
        if (hash == null) {
            return Component.translatable(KEY + "unavailable",
                    Component.translatable(KEY + "missing_git").withStyle(ChatFormatting.GRAY))
                    .withStyle(ChatFormatting.WHITE);
        }
        var release = Component.literal(baseVersion).withStyle(ChatFormatting.GOLD);
        var summary = distance == null ? Component.translatable(KEY + "untagged", commitHash())
                : distance == 0 ? Component.translatable(KEY + "release", release, commitHash())
                : Component.translatable(KEY + "development", release, commitCount(), commitHash());
        summary.withStyle(ChatFormatting.WHITE);
        if (dirty) {
            summary.append(Component.translatable(KEY + "dirty").withStyle(ChatFormatting.RED));
        }
        return summary.append("\n").append(Component.translatable(KEY + "time",
                TIMESTAMP.format(committedAt.atZone(zone))).withStyle(ChatFormatting.AQUA));
    }
}
