package org.demonz.dev.dzeconomy.update;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class UpdateCheckerTest {

    private static UpdateCandidate candidate(String version, String source) {
        return new UpdateCandidate(version, source, "https://example.invalid/" + version, "release");
    }

    @Test
    @DisplayName("Dual-source selection picks the newest semantic version")
    void selectLatestPicksNewest() {
        UpdateCandidate selected = UpdateCandidate.selectLatest("2.1.3", List.of(
                candidate("2.2.0", UpdateCandidate.SOURCE_MODRINTH),
                candidate("2.4.0", UpdateCandidate.SOURCE_DEMONZ),
                candidate("2.3.1", UpdateCandidate.SOURCE_MODRINTH)));

        assertThat(selected).isNotNull();
        assertThat(selected.getVersionNumber()).isEqualTo("2.4.0");
        assertThat(selected.getSource()).isEqualTo(UpdateCandidate.SOURCE_DEMONZ);
    }

    @Test
    @DisplayName("Selection ignores equal, older and invalid versions")
    void selectLatestIgnoresNonNewer() {
        UpdateCandidate selected = UpdateCandidate.selectLatest("2.4.0", List.of(
                candidate("2.4.0", UpdateCandidate.SOURCE_DEMONZ),
                candidate("2.1.0", UpdateCandidate.SOURCE_MODRINTH),
                candidate("not-a-version", UpdateCandidate.SOURCE_MODRINTH)));

        assertThat(selected).isNull();
    }

    @Test
    @DisplayName("Prerelease suffixes order below their release")
    void selectLatestPrereleaseOrdering() {
        UpdateCandidate selected = UpdateCandidate.selectLatest("2.4.0-beta.1", List.of(
                candidate("2.4.0-beta.2", UpdateCandidate.SOURCE_DEMONZ),
                candidate("2.4.0", UpdateCandidate.SOURCE_MODRINTH)));

        assertThat(selected).isNotNull();
        assertThat(selected.getVersionNumber()).isEqualTo("2.4.0");
    }

    @Test
    @DisplayName("Channel filtering gates prerelease candidates")
    void channelAllowsMatrix() {
        assertThat(UpdateCandidate.channelAllows("stable", "release")).isTrue();
        assertThat(UpdateCandidate.channelAllows("stable", "beta")).isFalse();
        assertThat(UpdateCandidate.channelAllows("stable", "alpha")).isFalse();
        assertThat(UpdateCandidate.channelAllows("beta", "release")).isTrue();
        assertThat(UpdateCandidate.channelAllows("beta", "rc")).isTrue();
        assertThat(UpdateCandidate.channelAllows("beta", "beta")).isTrue();
        assertThat(UpdateCandidate.channelAllows("beta", "alpha")).isFalse();
        assertThat(UpdateCandidate.channelAllows("rc", "release")).isTrue();
        assertThat(UpdateCandidate.channelAllows("rc", "rc")).isTrue();
        assertThat(UpdateCandidate.channelAllows("rc", "beta")).isFalse();
        assertThat(UpdateCandidate.channelAllows("alpha", "alpha")).isTrue();
        assertThat(UpdateCandidate.channelAllows(null, "release")).isTrue();
    }

    @Test
    @DisplayName("Modrinth URL builder encodes loader, project, and game version")
    void modrinthUrlBuilderEncodesFilters() {
        String url = ModrinthAPIClient.buildVersionUrl("dzeconomy", "paper", "26.4.1");
        assertThat(url).contains("/project/dzeconomy/version?loaders=");
        assertThat(url).contains("paper");
        assertThat(url).contains("&game_versions=");
        assertThat(url).contains("26.4.1");

        String blankVersionUrl = ModrinthAPIClient.buildVersionUrl("my proj", "folia", "");
        assertThat(blankVersionUrl).contains("/project/my%20proj/version?loaders=");
        assertThat(blankVersionUrl).doesNotContain("game_versions");
    }

    @Test
    @DisplayName("DemonZ updates response parses into a candidate")
    void parseDemonZLatest() {
        String json = """
                {"project":{"slug":"dzeconomy"},"current_version":"2.1.3","latest_version":"2.4.0",
                 "has_update":true,"platform":"paper","mc_version":"26.4","channel":"stable",
                 "release":{"version":"2.4.0","channel":"stable","is_prerelease":false},
                 "download":{"url":"https://demonz.org/api/projects/download/dzeconomy?platform=paper",
                             "direct_url":"https://example.invalid/DZEconomy-2.4.0.jar",
                             "sha256":"abc123"}}
                """;

        UpdateCandidate candidate = DemonZAPIClient.parseLatest(json);

        assertThat(candidate).isNotNull();
        assertThat(candidate.getVersionNumber()).isEqualTo("2.4.0");
        assertThat(candidate.getSource()).isEqualTo(UpdateCandidate.SOURCE_DEMONZ);
        assertThat(candidate.getDownloadUrl()).contains("demonz.org");
        assertThat(candidate.getVersionType()).isEqualTo("release");
    }

    @Test
    @DisplayName("DemonZ prerelease channel maps to prerelease version type")
    void parseDemonZPrerelease() {
        String json = """
                {"latest_version":"2.5.0-beta.1","has_update":true,
                 "release":{"version":"2.5.0-beta.1","channel":"beta","is_prerelease":true},
                 "download":{"direct_url":"https://example.invalid/DZEconomy-2.5.0-beta.1.jar"}}
                """;

        UpdateCandidate candidate = DemonZAPIClient.parseLatest(json);

        assertThat(candidate).isNotNull();
        assertThat(candidate.getVersionType()).isEqualTo("beta");
        assertThat(candidate.getDownloadUrl()).isEqualTo("https://example.invalid/DZEconomy-2.5.0-beta.1.jar");
    }

    @Test
    @DisplayName("Modrinth versions response parses into candidates with primary file")
    void parseModrinthCandidates() {
        String json = """
                [{"id":"abc","version_number":"2.4.0","version_type":"release",
                  "files":[{"url":"https://example.invalid/secondary.jar","primary":false},
                           {"url":"https://example.invalid/primary.jar","primary":true}]},
                 {"id":"def","version_number":"2.5.0-beta.1","version_type":"beta",
                  "files":[{"url":"https://example.invalid/beta.jar","primary":true}]}]
                """;

        List<UpdateCandidate> candidates = ModrinthAPIClient.parseCandidates(json);

        assertThat(candidates).hasSize(2);
        assertThat(candidates.get(0).getVersionNumber()).isEqualTo("2.4.0");
        assertThat(candidates.get(0).getDownloadUrl()).isEqualTo("https://example.invalid/primary.jar");
        assertThat(candidates.get(0).getVersionType()).isEqualTo("release");
        assertThat(candidates.get(1).getVersionNumber()).isEqualTo("2.5.0-beta.1");
        assertThat(candidates.get(1).getSource()).isEqualTo(UpdateCandidate.SOURCE_MODRINTH);
    }
}
