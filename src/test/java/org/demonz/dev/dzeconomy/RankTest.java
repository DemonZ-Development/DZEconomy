package org.demonz.dev.dzeconomy;

import org.demonz.dev.dzeconomy.manager.RankManager;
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

    private static Rank rank(String name, int priority, double moneyMultiplier) {
        return new Rank(name, name, priority, Collections.emptyMap(),
                Map.of("money", moneyMultiplier), Map.of(), List.of());
    }

    @Test
    @DisplayName("Multi-group resolution picks highest priority, primary wins ties")
    void testSortByPriority() {
        Rank vip = rank("vip", 1, 1.25);
        Rank premium = rank("premium", 2, 1.5);
        Rank mythic = rank("mythic", 2, 2.0);

        List<Rank> sorted = RankManager.sortByPriority(List.of(vip, mythic, premium), "premium");

        assertThat(sorted).extracting(Rank::getName).containsExactly("premium", "mythic", "vip");
    }

    @Test
    @DisplayName("Highest stacking mode uses only the top rank multiplier")
    void testCombineHighest() {
        double result = RankManager.combineMultipliers("highest", 1.5, List.of(1.5, 1.25));
        assertThat(result).isEqualTo(1.5);
    }

    @Test
    @DisplayName("Multiply stacking multiplies every matched multiplier")
    void testCombineMultiply() {
        double result = RankManager.combineMultipliers("multiply", 1.5, List.of(1.5, 1.25, 2.0));
        assertThat(result).isEqualTo(3.75);
    }

    @Test
    @DisplayName("Add stacking sums bonuses on top of 1.0")
    void testCombineAdd() {
        double result = RankManager.combineMultipliers("add", 1.5, List.of(1.5, 1.25, 2.0));
        assertThat(result).isEqualTo(2.75);
    }

    @Test
    @DisplayName("Unknown stacking modes normalise to highest")
    void testNormalizeStackingMode() {
        assertThat(RankManager.normalizeStackingMode(null)).isEqualTo("highest");
        assertThat(RankManager.normalizeStackingMode("bogus")).isEqualTo("highest");
        assertThat(RankManager.normalizeStackingMode(" MULTIPLY ")).isEqualTo("multiply");
        assertThat(RankManager.normalizeStackingMode("add")).isEqualTo("add");
    }

    @Test
    @DisplayName("Stacked multipliers are clamped to a sane range")
    void testCombineClamp() {
        double multiplied = RankManager.combineMultipliers("multiply", 20.0, List.of(20.0, 20.0, 20.0));
        assertThat(multiplied).isEqualTo(RankManager.MAX_STACKED_MULTIPLIER);

        double negative = RankManager.combineMultipliers("add", 1.0, List.of(0.0, 0.0));
        assertThat(negative).isEqualTo(0.0);
    }
}
