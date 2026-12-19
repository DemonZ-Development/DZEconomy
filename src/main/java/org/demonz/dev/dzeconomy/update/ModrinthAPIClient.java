package org.demonz.dev.dzeconomy.update;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URI;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

public class ModrinthAPIClient {

    private static final String API_BASE = "https://api.modrinth.com/v2";

    private final String projectId;
    private final String userAgent;

    public ModrinthAPIClient(String projectId, String pluginVersion) {
        this.projectId = projectId;
        this.userAgent = "DZEconomy/" + pluginVersion + " (https://github.com/DemonZ-Development/DZEconomy)";
    }

    public List<UpdateCandidate> fetchCandidates(String platformLoader) throws Exception {
        return fetchCandidates(platformLoader, null);
    }

    public List<UpdateCandidate> fetchCandidates(String platformLoader, String mcVersion) throws Exception {
        String url = buildVersionUrl(projectId, platformLoader, mcVersion);

        HttpURLConnection conn = (HttpURLConnection) URI.create(url).toURL().openConnection();
        conn.setRequestMethod("GET");
        conn.setRequestProperty("User-Agent", userAgent);
        conn.setRequestProperty("Accept", "application/json");
        conn.setConnectTimeout(10000);
        conn.setReadTimeout(10000);

        try {
            int responseCode = conn.getResponseCode();
            if (responseCode != 200) {
                throw new RuntimeException("Modrinth API returned status " + responseCode);
            }
            StringBuilder response = new StringBuilder();
            try (BufferedReader reader = new BufferedReader(new InputStreamReader(conn.getInputStream(), StandardCharsets.UTF_8))) {
                String line;
                while ((line = reader.readLine()) != null) {
                    response.append(line);
                }
            }
            return parseCandidates(response.toString());
        } finally {
            conn.disconnect();
        }
    }

    public ModrinthVersion fetchLatestVersion() throws Exception {
        List<UpdateCandidate> candidates = fetchCandidates("paper");
        UpdateCandidate best = null;
        SemanticVersion bestParsed = null;
        for (UpdateCandidate candidate : candidates) {
            try {
                SemanticVersion parsed = new SemanticVersion(candidate.getVersionNumber());
                if (best == null || parsed.compareTo(bestParsed) > 0) {
                    best = candidate;
                    bestParsed = parsed;
                }
            } catch (Exception ignored) {
            }
        }
        return best != null ? new ModrinthVersion(best.getVersionNumber(), best.getVersionNumber()) : null;
    }

    static String buildVersionUrl(String projectId, String platformLoader, String mcVersion) {
        String encodedProject = URLEncoder.encode(projectId, StandardCharsets.UTF_8).replace("+", "%20");
        String loaders = URLEncoder.encode("[\"" + platformLoader + "\"]", StandardCharsets.UTF_8);
        StringBuilder url = new StringBuilder(API_BASE)
                .append("/project/")
                .append(encodedProject)
                .append("/version?loaders=")
                .append(loaders);
        if (mcVersion != null && !mcVersion.isBlank()) {
            String games = URLEncoder.encode("[\"" + mcVersion.trim() + "\"]", StandardCharsets.UTF_8);
            url.append("&game_versions=").append(games);
        }
        return url.toString();
    }

    static List<UpdateCandidate> parseCandidates(String json) {
        List<UpdateCandidate> candidates = new ArrayList<>();
        if (json == null || json.isBlank()) {
            return candidates;
        }
        JsonArray versions = JsonParser.parseString(json).getAsJsonArray();
        for (JsonElement element : versions) {
            if (!element.isJsonObject()) {
                continue;
            }
            JsonObject candidate = element.getAsJsonObject();
            if (!candidate.has("version_number") || candidate.get("version_number").isJsonNull()) {
                continue;
            }
            String versionNumber = candidate.get("version_number").getAsString();
            String versionType = candidate.has("version_type") && !candidate.get("version_type").isJsonNull()
                    ? candidate.get("version_type").getAsString() : "release";
            String downloadUrl = null;
            if (candidate.has("files") && candidate.get("files").isJsonArray()) {
                JsonArray files = candidate.getAsJsonArray("files");
                for (JsonElement fileElement : files) {
                    if (!fileElement.isJsonObject()) continue;
                    JsonObject file = fileElement.getAsJsonObject();
                    boolean primary = file.has("primary") && file.get("primary").getAsBoolean();
                    if ((primary || downloadUrl == null) && file.has("url") && !file.get("url").isJsonNull()) {
                        downloadUrl = file.get("url").getAsString();
                        if (primary) break;
                    }
                }
            }
            candidates.add(new UpdateCandidate(versionNumber, UpdateCandidate.SOURCE_MODRINTH, downloadUrl, versionType));
        }
        return candidates;
    }
}
