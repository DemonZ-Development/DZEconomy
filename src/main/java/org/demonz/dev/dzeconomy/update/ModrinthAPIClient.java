package org.demonz.dev.dzeconomy.update;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URI;
import java.nio.charset.StandardCharsets;

public class ModrinthAPIClient {

    private static final String API_BASE = "https://api.modrinth.com/v2";
    private static final String LOADERS = "%5B%22paper%22,%22spigot%22,%22bukkit%22%5D";

    private final String projectId;
    private final String userAgent;

    public ModrinthAPIClient(String projectId, String pluginVersion) {
        this.projectId = projectId;
        this.userAgent = "DZEconomy/" + pluginVersion + " (https://github.com/DemonZ-Development/DZEconomy)";
    }

    public ModrinthVersion fetchLatestVersion() throws Exception {
        String url = API_BASE + "/project/" + projectId + "/version?loaders=" + LOADERS;

        HttpURLConnection conn = (HttpURLConnection) URI.create(url).toURL().openConnection();
        conn.setRequestMethod("GET");
        conn.setRequestProperty("User-Agent", userAgent);
        conn.setRequestProperty("Accept", "application/json");
        conn.setConnectTimeout(10000);
        conn.setReadTimeout(10000);

        try {
            int responseCode = conn.getResponseCode();
            if (responseCode != 200) {
                try (java.io.InputStream err = conn.getErrorStream()) {
                    if (err != null) {
                        byte[] buffer = new byte[1024];
                        while (err.read(buffer) != -1) {
                        }
                    }
                }
                throw new RuntimeException("Modrinth API returned status " + responseCode);
            }

            StringBuilder response = new StringBuilder();
            try (BufferedReader reader = new BufferedReader(new InputStreamReader(conn.getInputStream(), StandardCharsets.UTF_8))) {
                String line;
                while ((line = reader.readLine()) != null) {
                    response.append(line);
                }
            }

            JsonArray versions = JsonParser.parseString(response.toString()).getAsJsonArray();
            if (versions.size() == 0) {
                return null;
            }

            JsonObject latest = null;
            String latestDate = null;
            for (JsonElement element : versions) {
                if (!element.isJsonObject()) {
                    continue;
                }
                JsonObject candidate = element.getAsJsonObject();
                if (!candidate.has("version_number") || !candidate.has("id")) {
                    continue;
                }
                String published = candidate.has("date_published")
                        ? candidate.get("date_published").getAsString()
                        : "";
                if (latest == null || published.compareTo(latestDate) > 0) {
                    latest = candidate;
                    latestDate = published;
                }
            }

            if (latest == null) {
                return null;
            }

            String versionNumber = latest.get("version_number").getAsString();
            String versionId = latest.get("id").getAsString();

            return new ModrinthVersion(versionId, versionNumber);
        } finally {
            conn.disconnect();
        }
    }
}
