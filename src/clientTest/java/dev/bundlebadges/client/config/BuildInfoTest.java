package dev.bundlebadges.client.config;

import static dev.bundlebadges.test.TestSupport.check;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.TextColor;

public final class BuildInfoTest {
    private BuildInfoTest() {
    }

    public static void run() throws IOException {
        String hash = "abcdef0123456789abcdef0123456789abcdef01";
        Instant time = Instant.parse("2026-12-13T22:08:17Z");
        var json = new JsonObject();
        json.addProperty("version", "5.5.5");
        json.addProperty("commit", hash);
        json.addProperty("committedAt", time.toString());
        json.addProperty("release", true);
        json.addProperty("dirty", false);
        json.addProperty("commitsSinceRelease", 0);
        var build = BuildInfo.parse(json);
        check(build.label(ZoneOffset.UTC).getString().equals("5.5.5 (2026-12-13)"), "UTC date");
        check(build.label(ZoneId.of("Asia/Shanghai")).getString().equals("5.5.5 (2026-12-14)"), "Local date crosses midnight");
        var tooltip = build.details(ZoneId.of("Asia/Shanghai"));
        check(tooltip.getString().equals("2026-12-14 06:08:17"), "Tooltip shows local commit time to the second");
        check(TextColor.fromLegacyFormat(ChatFormatting.BLUE).equals(tooltip.getStyle().getColor()), "Blue date");
        json.addProperty("release", false);
        check(BuildInfo.parse(json).version().getString().equals("5.5.5"), "Exact tag despite project version mismatch");
        json.addProperty("dirty", true);
        check(BuildInfo.parse(json).version().getString().equals("5.5.5-dirty"), "Dirty tag omits distance and hash");
        json.addProperty("dirty", false);
        json.addProperty("commitsSinceRelease", 8);
        check(BuildInfo.parse(json).version().getString().equals("5.5.5-8-gabcdef0"), "Development build");
        json.addProperty("dirty", true);
        var label = BuildInfo.parse(json).label(ZoneOffset.UTC);
        check(label.getString().equals("5.5.5-8-gabcdef0-dirty (2026-12-13)"), "Uncommitted changes");
        check(colorOf(label, "8") == 0x55FF55, "Green commit count");
        check(colorOf(label, "abcdef0") == 0xFFFF55, "Yellow hash");
        check(colorOf(label, "dirty") == 0xFF5555, "Red dirty marker");
        json.addProperty("version", "dev");
        json.add("commitsSinceRelease", com.google.gson.JsonNull.INSTANCE);
        check(BuildInfo.parse(json).version().getString().equals("dev-gabcdef0-dirty"), "No reachable tag");
        check(new BuildInfo(Component.literal("5.5.5"), null).label(ZoneOffset.UTC).getString().equals("5.5.5"),
                "No fabricated date");
        try (var stream = BuildInfo.class.getResourceAsStream("/META-INF/bundle_badges/build-info.json")) {
            check(stream != null, "Generated build information is on the client classpath");
            var resource = JsonParser.parseReader(new InputStreamReader(stream, StandardCharsets.UTF_8)).getAsJsonObject();
            var expected = BuildInfo.parse(resource);
            check(!expected.version().getString().isBlank(), "Generated version is present");
            check(expected.equals(BuildInfo.load()), "Loaded build information matches the generated resource");
        }
    }

    private static int colorOf(Component label, String text) {
        return label.getSiblings().stream().filter(part -> part.getString().equals(text))
                .findFirst().orElseThrow().getStyle().getColor().getValue();
    }
}
