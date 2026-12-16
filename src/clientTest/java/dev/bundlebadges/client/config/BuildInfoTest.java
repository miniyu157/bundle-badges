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
import java.util.HashMap;
import java.util.Optional;
import net.minecraft.locale.Language;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FormattedText;
import net.minecraft.network.chat.Style;
import net.minecraft.util.FormattedCharSequence;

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
        var utcLabel = build.label(ZoneOffset.UTC);
        check(utcLabel.getString().equals("5.5.5 (2026-12-13)"), "UTC date");
        check(colorOf(utcLabel, "5.5.5") == 0xAAAAAA, "Gray version");
        check(colorOf(utcLabel, " (2026-12-13)") == 0x808080, "Dim date and parentheses");
        check(build.label(ZoneId.of("Asia/Shanghai")).getString().equals("5.5.5 (2026-12-14)"), "Local date crosses midnight");
        check(build.hash().equals(hash), "Full commit hash");
        checkTooltips(time, hash);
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
        check(new BuildInfo("5.5.5", null, null, false, null).label(ZoneOffset.UTC).getString().equals("5.5.5"),
                "No fabricated date");
        try (var stream = BuildInfo.class.getResourceAsStream("/META-INF/bundle_badges/build-info.json")) {
            check(stream != null, "Generated build information is on the client classpath");
            var resource = JsonParser.parseReader(new InputStreamReader(stream, StandardCharsets.UTF_8)).getAsJsonObject();
            var expected = BuildInfo.parse(resource);
            check(!expected.version().getString().isBlank(), "Generated version is present");
            check(expected.equals(BuildInfo.load()), "Loaded build information matches the generated resource");
        }
    }

    private static void checkTooltips(Instant time, String hash) throws IOException {
        Language original = Language.getInstance();
        var zone = ZoneId.of("Asia/Shanghai");
        var missing = BuildInfo.parse(JsonParser.parseString("{\"version\":\"dev\"}").getAsJsonObject());
        try {
            Language.inject(language("zh_cn"));
            String metadata = "\n提交哈希: " + hash + "\n提交时间: 2026-12-14 06:08:17 (UTC+08:00)";
            for (boolean dirty : new boolean[]{false, true}) {
                String suffix = (dirty ? " (已在本地修改)" : "") + metadata;
                var release = new BuildInfo("5.5.5", hash, 0, dirty, time);
                check(release.details(zone).getString().equals("正式版 5.5.5" + suffix), "Release tooltip");
                var dev = new BuildInfo("5.5.5", hash, 8, dirty, time).details(zone);
                check(dev.getString().equals("基于正式版 5.5.5 之后的第 8 个提交" + suffix), "Development tooltip");
                check(colorOf(dev, "5.5.5") == 0xFFAA00, "Gold release");
                check(colorOf(dev, "8") == 0x55FF55, "Green distance");
                check(colorOf(dev, "提交哈希: ") == 0xFFFF55, "Yellow hash label");
                check(colorOf(dev, "abcdef0") == 0xFFFF55, "Yellow short hash in tooltip");
                check(colorOf(dev, hash.substring(7)) == 0xB2B23B, "Dim yellow hash suffix");
                check(colorOf(dev, "2026-12-14 06:08:17 (UTC+08:00)") == 0x55FFFF, "Aqua time");
                if (dirty) {
                    check(colorOf(dev, " (已在本地修改)") == 0xFF5555, "Red local changes");
                }
                var untagged = new BuildInfo("dev", hash, null, dirty, time);
                check(untagged.details(zone).getString().equals("开发版" + suffix), "Untagged tooltip");
            }
            check(missing.details(zone).getString().equals("开发版，无法获取 Git 提交信息"), "No timestamp without Git");
            check(colorOf(missing.details(zone), "无法获取 Git 提交信息") == 0xAAAAAA, "Gray fallback");
            Language.inject(language("en_us"));
            var dev = new BuildInfo("5.5.5", hash, 2, true, time);
            check(dev.details(zone).getString().equals(
                    "Release 5.5.5 + 2 commits (modified locally)\nCommit hash: " + hash
                            + "\nCommit time: 2026-12-14 06:08:17 (UTC+08:00)"), "English tooltip");
            check(missing.details(zone).getString().equals("Development build, Git commit information unavailable"),
                    "English fallback");
        } finally {
            Language.inject(original);
        }
    }

    private static Language language(String locale) throws IOException {
        var translations = new HashMap<String, String>();
        try (var stream = BuildInfo.class.getResourceAsStream("/assets/bundle_badges/lang/" + locale + ".json")) {
            Language.loadFromJson(stream, translations::put);
        }
        return new Language() {
            public String getOrDefault(String key, String fallback) {
                return translations.getOrDefault(key, fallback);
            }

            public boolean has(String key) {
                return translations.containsKey(key);
            }

            public boolean isDefaultRightToLeft() {
                return false;
            }

            public FormattedCharSequence getVisualOrder(FormattedText text) {
                return Language.DEFAULT_INSTANCE.getVisualOrder(text);
            }
        };
    }

    private static int colorOf(Component label, String text) {
        FormattedText.StyledContentConsumer<Integer> findColor = (style, part) ->
                text.equals(part) ? Optional.of(style.getColor().getValue()) : Optional.empty();
        //? if >=26.4 {
        return label.visitUnbounded(findColor, Style.EMPTY).orElseThrow();
        //?} else {
        /*return label.visit(findColor, Style.EMPTY).orElseThrow();
        *///?}
    }
}
