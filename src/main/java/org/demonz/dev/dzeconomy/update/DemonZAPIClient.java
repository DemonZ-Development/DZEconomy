package org.demonz.dev.dzeconomy.update;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URI;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;

public class DemonZAPIClient {

    private static final String API_BASE = "https://demonz.org/api/projects";

    private final String slug;
    private final String userAgent;

    public DemonZAPIClient(String slug, String pluginVersion) {
        this.slug = slug;
        this.userAgent = "DZEconomy/" + pluginVersion + " (https://github.com/DemonZ-Development/DZEconomy)";
    }

    public UpdateCandidate fetchLatest(String currentVersion, String platform, String mcVersion, String channel)
            throws Exception {
        String url = API_BASE + "/" + encode(slug) + "/updates"
                + "?current_version=" + encode(currentVersion)
                + "&platform=" + encode(platform)
                + "&mc=" + encode(mcVersion)
                + "&channel=" + encode(channel);

        HttpURLConnection conn = (HttpURLConnection) URI.create(url).toURL().openConnection();
        conn.setRequestMethod("GET");
        conn.setRequestProperty("User-Agent", userAgent);
        conn.setRequestProperty("Accept", "application/json");
        conn.setConnectTimeout(10000);
        conn.setReadTimeout(10000);

        try {
            int responseCode = conn.getResponseCode();
            if (responseCode != 200) {
                throw new RuntimeException("DemonZ API returned status " + responseCode);
            }
            StringBuilder response = new StringBuilder();
            try (BufferedReader reader = new BufferedReader(new InputStreamReader(conn.getInputStream(), StandardCharsets.UTF_8))) {
                String line;
                while ((line = reader.readLine()) != null) {
                    response.append(line);
                }
            }
            return parseLatest(response.toString());
        } finally {
            conn.disconnect();
        }
    }

    static UpdateCandidate parseLatest(String json) {
        if (json == null || json.isBlank()) {
            return null;
        }
        JsonObject root = JsonParser.parseString(json).getAsJsonObject();
        if (!root.has("latest_version") || root.get("latest_version").isJsonNull()) {
            return null;
        }
        String versionNumber = root.get("latest_version").getAsString();

        String downloadUrl = null;
        if (root.has("download") && root.get("download").isJsonObject()) {
            JsonObject download = root.getAsJsonObject("download");
            if (download.has("url") && !download.get("url").isJsonNull()) {
                downloadUrl = download.get("url").getAsString();
            } else if (download.has("direct_url") && !download.get("direct_url").isJsonNull()) {
                downloadUrl = download.get("direct_url").getAsString();
            }
        }

        String versionType = "release";
        if (root.has("release") && root.get("release").isJsonObject()) {
            JsonObject release = root.getAsJsonObject("release");
            boolean prerelease = release.has("is_prerelease") && release.get("is_prerelease").getAsBoolean();
            String channel = release.has("channel") && !release.get("channel").isJsonNull()
                    ? release.get("channel").getAsString() : null;
            if (channel != null && !channel.isBlank() && !channel.equalsIgnoreCase("stable")) {
                versionType = channel.toLowerCase(java.util.Locale.ROOT);
            } else if (prerelease) {
                versionType = "beta";
            }
        }

        return new UpdateCandidate(versionNumber, UpdateCandidate.SOURCE_DEMONZ, downloadUrl, versionType);
    }

    private static String encode(String value) {
        return URLEncoder.encode(value == null ? "" : value, StandardCharsets.UTF_8);
    }
}
