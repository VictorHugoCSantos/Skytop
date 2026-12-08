package dev.heartbrokxn.skytop.core.update;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Information about the newest GitHub release. Parsing and version comparison only; Skytop never
 * downloads or runs anything from a release. The player installs updates by hand.
 */
public record ReleaseInfo(String tag, String pageUrl, boolean prerelease, String sha256SumsUrl) {

    private static final Pattern VERSION = Pattern.compile("v?(\\d+)(?:\\.(\\d+))?(?:\\.(\\d+))?(?:-([0-9A-Za-z.-]+))?");

    /** Parses the response of {@code GET /repos/{owner}/{repo}/releases/latest}. */
    public static Optional<ReleaseInfo> parse(String json) {
        try {
            JsonElement parsed = JsonParser.parseString(json);
            if (!parsed.isJsonObject()) {
                return Optional.empty();
            }
            JsonObject o = parsed.getAsJsonObject();
            String tag = o.get("tag_name").getAsString();
            String url = o.get("html_url").getAsString();
            if (!VERSION.matcher(tag).matches() || !url.startsWith("https://github.com/")) {
                return Optional.empty();
            }
            boolean pre = o.has("prerelease") && o.get("prerelease").getAsBoolean();
            String sums = "";
            if (o.has("assets") && o.get("assets").isJsonArray()) {
                JsonArray assets = o.getAsJsonArray("assets");
                for (JsonElement a : assets) {
                    JsonObject asset = a.getAsJsonObject();
                    if (asset.get("name").getAsString().equalsIgnoreCase("SHA256SUMS.txt")) {
                        sums = asset.get("browser_download_url").getAsString();
                    }
                }
            }
            return Optional.of(new ReleaseInfo(tag, url, pre, sums));
        } catch (RuntimeException e) {
            return Optional.empty();
        }
    }

    /**
     * True when {@code candidate} is a newer version than {@code current}. Missing parts count as 0 and a
     * pre-release ("1.0-beta") is older than the same number without one ("1.0"). Unparseable input is never newer.
     */
    public static boolean isNewer(String candidate, String current) {
        int[] a = parts(candidate);
        int[] b = parts(current);
        if (a == null || b == null) {
            return false;
        }
        for (int i = 0; i < 3; i++) {
            if (a[i] != b[i]) {
                return a[i] > b[i];
            }
        }
        boolean aPre = isPre(candidate);
        boolean bPre = isPre(current);
        if (aPre != bPre) {
            return !aPre;
        }
        return aPre && comparePre(pre(candidate), pre(current)) > 0;
    }

    private static int[] parts(String v) {
        if (v == null) {
            return null;
        }
        Matcher m = VERSION.matcher(v.strip());
        if (!m.matches()) {
            return null;
        }
        try {
            return new int[] {Integer.parseInt(m.group(1)), m.group(2) == null ? 0 : Integer.parseInt(m.group(2)),
                    m.group(3) == null ? 0 : Integer.parseInt(m.group(3))};
        } catch (NumberFormatException e) {
            return null;
        }
    }

    private static boolean isPre(String v) {
        return pre(v) != null;
    }

    private static String pre(String v) {
        Matcher m = VERSION.matcher(v.strip());
        return m.matches() ? m.group(4) : null;
    }

    private static int comparePre(String a, String b) {
        return a.compareToIgnoreCase(b);
    }
}
