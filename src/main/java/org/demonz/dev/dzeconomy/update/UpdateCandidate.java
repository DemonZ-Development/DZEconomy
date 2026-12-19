package org.demonz.dev.dzeconomy.update;

import java.util.Collection;
import java.util.Locale;

public class UpdateCandidate {

    public static final String SOURCE_DEMONZ = "demonz";
    public static final String SOURCE_MODRINTH = "modrinth";

    private final String versionNumber;
    private final String source;
    private final String downloadUrl;
    private final String versionType;

    public UpdateCandidate(String versionNumber, String source, String downloadUrl, String versionType) {
        this.versionNumber = versionNumber;
        this.source = source;
        this.downloadUrl = downloadUrl;
        this.versionType = versionType;
    }

    public String getVersionNumber() {
        return versionNumber;
    }

    public String getSource() {
        return source;
    }

    public String getDownloadUrl() {
        return downloadUrl;
    }

    public String getVersionType() {
        return versionType;
    }

    public static boolean channelAllows(String channel, String versionType) {
        String normalizedChannel = channel == null ? "stable" : channel.trim().toLowerCase(Locale.ROOT);
        String type = versionType == null ? "release" : versionType.trim().toLowerCase(Locale.ROOT);
        return switch (normalizedChannel) {
            case "alpha" -> true;
            case "beta" -> type.equals("release") || type.equals("stable") || type.equals("rc") || type.equals("beta");
            case "rc" -> type.equals("release") || type.equals("stable") || type.equals("rc");
            default -> type.equals("release") || type.equals("stable");
        };
    }

    public static UpdateCandidate selectLatest(String currentVersion, Collection<UpdateCandidate> candidates) {
        if (candidates == null || candidates.isEmpty()) {
            return null;
        }
        SemanticVersion current;
        try {
            current = new SemanticVersion(currentVersion);
        } catch (Exception e) {
            return null;
        }

        UpdateCandidate best = null;
        SemanticVersion bestVersion = null;
        for (UpdateCandidate candidate : candidates) {
            if (candidate == null || candidate.versionNumber == null || candidate.versionNumber.isBlank()) {
                continue;
            }
            SemanticVersion parsed;
            try {
                parsed = new SemanticVersion(candidate.versionNumber);
            } catch (Exception e) {
                continue;
            }
            if (!parsed.isNewerThan(current)) {
                continue;
            }
            if (best == null || parsed.compareTo(bestVersion) > 0
                    || (parsed.compareTo(bestVersion) == 0 && preferredOver(candidate, best))) {
                best = candidate;
                bestVersion = parsed;
            }
        }
        return best;
    }

    private static boolean preferredOver(UpdateCandidate candidate, UpdateCandidate currentBest) {
        boolean candidateHasUrl = candidate.downloadUrl != null && !candidate.downloadUrl.isBlank();
        boolean bestHasUrl = currentBest.downloadUrl != null && !currentBest.downloadUrl.isBlank();
        if (candidateHasUrl != bestHasUrl) {
            return candidateHasUrl;
        }
        return SOURCE_DEMONZ.equals(candidate.source) && !SOURCE_DEMONZ.equals(currentBest.source);
    }
}
