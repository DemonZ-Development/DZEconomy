package org.demonz.dev.dzeconomy.util;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class MinecraftVersionTest {

    @Test
    @DisplayName("Parses legacy 1.x Bukkit version strings")
    void parseLegacy() {
        MinecraftVersion version = MinecraftVersion.parse("1.20.4-R0.1-SNAPSHOT");

        assertThat(version).isNotNull();
        assertThat(version.getDisplayVersion()).isEqualTo("1.20.4");
        assertThat(version.isYearBased()).isFalse();
        assertThat(version.isLegacyColorApi()).isFalse();
    }

    @Test
    @DisplayName("1.15 and older still use the legacy color API")
    void legacyColorApi() {
        assertThat(MinecraftVersion.parse("1.8.8").isLegacyColorApi()).isTrue();
        assertThat(MinecraftVersion.parse("1.15.2-R0.1-SNAPSHOT").isLegacyColorApi()).isTrue();
        assertThat(MinecraftVersion.parse("1.16-R0.1-SNAPSHOT").isLegacyColorApi()).isFalse();
        assertThat(MinecraftVersion.parse("1.16.5").isLegacyColorApi()).isFalse();
    }

    @Test
    @DisplayName("Parses year-based 26.3 releases")
    void parseYearBased() {
        MinecraftVersion version = MinecraftVersion.parse("26.3.build.214-stable");

        assertThat(version).isNotNull();
        assertThat(version.getMajor()).isEqualTo(26);
        assertThat(version.getMinor()).isEqualTo(3);
        assertThat(version.getDisplayVersion()).isEqualTo("26.3");
        assertThat(version.isYearBased()).isTrue();
        assertThat(version.isLegacyColorApi()).isFalse();
    }

    @Test
    @DisplayName("Parses 26.x patch and pre-release versions")
    void parseYearBasedVariants() {
        assertThat(MinecraftVersion.parse("26.3.1").getDisplayVersion()).isEqualTo("26.3.1");
        assertThat(MinecraftVersion.parse("26.3-pre-2.build.0-alpha").getDisplayVersion()).isEqualTo("26.3");
        assertThat(MinecraftVersion.parse("26.3-rc-1").getDisplayVersion()).isEqualTo("26.3");
    }

    @Test
    @DisplayName("26.x is newer than every legacy 1.x version")
    void yearBasedSortsAfterLegacy() {
        MinecraftVersion legacy = MinecraftVersion.parse("1.99.99");
        MinecraftVersion oldLegacy = MinecraftVersion.parse("1.19.4");
        MinecraftVersion modern = MinecraftVersion.parse("26.1");

        assertThat(modern.compareTo(legacy)).isPositive();
        assertThat(legacy.compareTo(modern)).isNegative();
        assertThat(modern.isOlderThan(1, 20)).isFalse();
        assertThat(legacy.isOlderThan(1, 20)).isFalse();
        assertThat(oldLegacy.isOlderThan(1, 20)).isTrue();
    }

    @Test
    @DisplayName("Patch versions compare correctly within the same scheme")
    void comparePatches() {
        assertThat(MinecraftVersion.parse("26.3.1").compareTo(MinecraftVersion.parse("26.3"))).isPositive();
        assertThat(MinecraftVersion.parse("1.21.11").compareTo(MinecraftVersion.parse("1.21.9"))).isPositive();
    }

    @Test
    @DisplayName("Invalid or missing input returns null instead of throwing")
    void parseInvalid() {
        assertThat(MinecraftVersion.parse(null)).isNull();
        assertThat(MinecraftVersion.parse("")).isNull();
        assertThat(MinecraftVersion.parse("not-a-version")).isNull();
    }

    @Test
    @DisplayName("Leading v prefix is accepted")
    void parseLeadingV() {
        MinecraftVersion version = MinecraftVersion.parse("v26.3");

        assertThat(version).isNotNull();
        assertThat(version.getDisplayVersion()).isEqualTo("26.3");
    }

    @Test
    @DisplayName("Parses all 26.x releases through 26.4.1 build alpha")
    void parseAll26xVersions() {
        assertThat(MinecraftVersion.parse("26.1").getDisplayVersion()).isEqualTo("26.1");
        assertThat(MinecraftVersion.parse("26.1.1").getDisplayVersion()).isEqualTo("26.1.1");
        assertThat(MinecraftVersion.parse("26.1.2").getDisplayVersion()).isEqualTo("26.1.2");
        assertThat(MinecraftVersion.parse("26.2").getDisplayVersion()).isEqualTo("26.2");
        assertThat(MinecraftVersion.parse("26.4").getDisplayVersion()).isEqualTo("26.4");
        assertThat(MinecraftVersion.parse("26.4.1").getDisplayVersion()).isEqualTo("26.4.1");
        MinecraftVersion alpha = MinecraftVersion.parse("26.4.1.build.74-alpha");
        assertThat(alpha).isNotNull();
        assertThat(alpha.getDisplayVersion()).isEqualTo("26.4.1");
        assertThat(alpha.isYearBased()).isTrue();
        assertThat(alpha.compareTo(MinecraftVersion.parse("26.4"))).isPositive();
    }
}
