package dev.bundlebadges.client.config;

import static dev.bundlebadges.test.TestSupport.check;

import com.google.gson.JsonNull;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;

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
        check(build.label(ZoneId.of("Asia/Shanghai")).getString().equals("5.5.5 (2026-12-14)"),
                "Local date crosses midnight");
        check(build.hash().equals(hash), "Full commit hash");

        json.addProperty("release", false);
        check(BuildInfo.parse(json).version().getString().equals("5.5.5"),
                "Exact tag despite project version mismatch");
        json.addProperty("dirty", true);
        check(BuildInfo.parse(json).version().getString().equals("5.5.5-dirty"),
                "Dirty tag omits distance and hash");
        json.addProperty("dirty", false);
        json.addProperty("commitsSinceRelease", 8);
        check(BuildInfo.parse(json).version().getString().equals("5.5.5-8-gabcdef0"), "Development build");
        json.addProperty("dirty", true);
        check(BuildInfo.parse(json).label(ZoneOffset.UTC).getString().equals("5.5.5-8-gabcdef0-dirty (2026-12-13)"),
                "Uncommitted changes");

        json.addProperty("version", "dev");
        json.add("commitsSinceRelease", JsonNull.INSTANCE);
        var untagged = BuildInfo.parse(json);
        check(untagged.version().getString().equals("dev-gabcdef0-dirty"), "No reachable tag");

        var missing = BuildInfo.parse(JsonParser.parseString("{\"version\":\"dev\"}").getAsJsonObject());
        check(missing.label(ZoneOffset.UTC).getString().equals("dev"), "No fabricated date when Git info is absent");

        // All build states produce details without throwing on null metadata.
        var zone = ZoneId.of("Asia/Shanghai");
        check(!build.details(zone).getString().isBlank(), "Release details render");
        check(!BuildInfo.parse(json).details(zone).getString().isBlank(), "Development/untagged details render");
        check(!missing.details(zone).getString().isBlank(), "Missing Git info produces fallback details");

        try (var stream = BuildInfo.class.getResourceAsStream("/META-INF/bundle_badges/build-info.json")) {
            check(stream != null, "Generated build information is on the client classpath");
            var resource = JsonParser.parseReader(new InputStreamReader(stream, StandardCharsets.UTF_8)).getAsJsonObject();
            var expected = BuildInfo.parse(resource);
            check(!expected.version().getString().isBlank(), "Generated version is present");
            check(expected.equals(BuildInfo.load()), "Loaded build information matches the generated resource");
        }
    }
}
