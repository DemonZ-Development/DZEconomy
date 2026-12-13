package org.demonz.dev.dzeconomy;

import org.demonz.dev.dzeconomy.rank.Rank;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

class RankTest {

    private static Rank rankWithPerks(Map<String, Object> perks) {
        return new Rank("vip", "&aVIP", 1,
                Collections.emptyMap(), Collections.emptyMap(), perks, List.of("dzeconomy.vip.chat"));
    }

    @Test
    @DisplayName("Bypass perk defaults to false and reads true")
    void testBypassPerk() {
        assertThat(rankWithPerks(Map.of()).canBypassCombatTag()).isFalse();

        Map<String, Object> perks = new HashMap<>();
        perks.put("bypass-combat-tag", true);
        assertThat(rankWithPerks(perks).canBypassCombatTag()).isTrue();
    }

    @Test
    @DisplayName("Cooldown multiplier applies only when reduced-cooldown is true")
    void testCooldownMultiplier() {
        Map<String, Object> perks = new HashMap<>();
        perks.put("cooldown-reduction", 0.5);
        assertThat(rankWithPerks(perks).getCooldownMultiplier()).isEqualTo(1.0);

        perks.put("reduced-cooldown", true);
        assertThat(rankWithPerks(perks).getCooldownMultiplier()).isEqualTo(0.5);
    }

    @Test
    @DisplayName("Non-positive cooldown factor falls back to 1.0")
    void testCooldownMultiplierInvalidFactor() {
        Map<String, Object> perks = new HashMap<>();
        perks.put("reduced-cooldown", true);
        perks.put("cooldown-reduction", 0.0);
        assertThat(rankWithPerks(perks).getCooldownMultiplier()).isEqualTo(1.0);
    }

    @Test
    @DisplayName("Daily limit multiplier applies only when increased-daily-limit is true")
    void testDailyLimitMultiplier() {
        Map<String, Object> perks = new HashMap<>();
        perks.put("limit-multiplier", 2.0);
        assertThat(rankWithPerks(perks).getDailyLimitMultiplier()).isEqualTo(1.0);

        perks.put("increased-daily-limit", true);
        assertThat(rankWithPerks(perks).getDailyLimitMultiplier()).isEqualTo(2.0);
    }

    @Test
    @DisplayName("Interest settings parse with safe defaults")
    void testInterestSettings() {
        Rank.InterestSettings def = rankWithPerks(Map.of()).getInterestSettings();
        assertThat(def.isEnabled()).isFalse();

        Map<String, Object> interest = new HashMap<>();
        interest.put("enabled", true);
        interest.put("rate", 0.1);
        interest.put("interval", 3600);
        interest.put("max-balance", 100000.0);
        Map<String, Object> perks = new HashMap<>();
        perks.put("interest", interest);

        Rank.InterestSettings parsed = rankWithPerks(perks).getInterestSettings();
        assertThat(parsed.isEnabled()).isTrue();
        assertThat(parsed.getRate()).isEqualTo(0.1);
        assertThat(parsed.getIntervalSeconds()).isEqualTo(3600);
        assertThat(parsed.getMaxBalance()).isEqualTo(100000.0);
    }

    @Test
    @DisplayName("Legacy constructor exposes empty perks and permissions")
    void testLegacyConstructor() {
        Rank rank = new Rank("default", "&7Default", 0,
                Collections.emptyMap(), Collections.emptyMap());

        assertThat(rank.canBypassCombatTag()).isFalse();
        assertThat(rank.getCooldownMultiplier()).isEqualTo(1.0);
        assertThat(rank.getDailyLimitMultiplier()).isEqualTo(1.0);
        assertThat(rank.getInterestSettings().isEnabled()).isFalse();
        assertThat(rank.getPermissions()).isEmpty();
    }

    @Test
    @DisplayName("Permissions list is preserved")
    void testPermissions() {
        assertThat(rankWithPerks(Map.of()).getPermissions()).containsExactly("dzeconomy.vip.chat");
    }
}
