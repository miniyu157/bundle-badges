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

record BuildInfo(Component version, Instant committedAt) {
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
        return new BuildInfo(Component.literal("dev"), null);
    }

    static BuildInfo parse(JsonObject json) {
        var version = Component.literal(json.get("version").getAsString());
        if (!json.has("commit")) {
            return new BuildInfo(version, null);
        }
        Instant time = Instant.parse(json.get("committedAt").getAsString());
        // Release validation also checks the project version. Only Git state affects the label.
        var count = json.get("commitsSinceRelease");
        if (count.isJsonNull() || count.getAsInt() > 0) {
            if (!count.isJsonNull()) {
                version.append("-").append(Component.literal(count.getAsString()).withStyle(ChatFormatting.GREEN));
            }
            String hash = json.get("commit").getAsString().substring(0, 7);
            version.append("-g").append(Component.literal(hash).withStyle(ChatFormatting.YELLOW));
        }
        if (json.get("dirty").getAsBoolean()) {
            version.append("-").append(Component.literal("dirty").withStyle(ChatFormatting.RED));
        }
        return new BuildInfo(version, time);
    }

    Component label(ZoneId zone) {
        var label = version.copy().withStyle(ChatFormatting.GRAY);
        if (committedAt != null) {
            label.append(" (" + committedAt.atZone(zone).toLocalDate() + ")");
        }
        return label;
    }

    Component details(ZoneId zone) {
        return Component.literal(TIMESTAMP.format(committedAt.atZone(zone))).withStyle(ChatFormatting.BLUE);
    }
}
