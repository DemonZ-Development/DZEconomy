package org.demonz.dev.dzeconomy.manager;

import org.demonz.dev.dzeconomy.DZEconomy;
import org.demonz.dev.dzeconomy.currency.CurrencyType;
import org.demonz.dev.dzeconomy.rank.Rank;
import org.demonz.dev.dzeconomy.rank.Rank.RankCurrencySettings;
import org.bukkit.Bukkit;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.permissions.PermissionAttachment;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

public class RankManager {

    public static final double DEFAULT_TRANSFER_TAX = 0.05;
    public static final double MAX_STACKED_MULTIPLIER = 100.0;

    public static final String STACKING_HIGHEST = "highest";
    public static final String STACKING_MULTIPLY = "multiply";
    public static final String STACKING_ADD = "add";

    private final DZEconomy plugin;
    private final ConcurrentHashMap<String, Rank> ranks = new ConcurrentHashMap<>();
    private final ConcurrentHashMap<UUID, Rank> playerRanks = new ConcurrentHashMap<>();
    private final ConcurrentHashMap<UUID, List<Rank>> matchedRanks = new ConcurrentHashMap<>();
    private final ConcurrentHashMap<UUID, PermissionAttachment> attachments = new ConcurrentHashMap<>();
    private String defaultRankName = "default";
    private String stackingMode = STACKING_HIGHEST;
    private boolean autoAttachPermissions = false;

    public RankManager(DZEconomy plugin) {
        this.plugin = plugin;
    }

    public void loadRanks() {
        ranks.clear();
        playerRanks.clear();
        matchedRanks.clear();

        FileConfiguration ranksConfig = plugin.getConfigManager().getRanks();
        if (ranksConfig == null) {
            plugin.getLogger().warning("ranks.yml is null, cannot load ranks!");
            return;
        }

        defaultRankName = ranksConfig.getString("default-rank", "default");
        stackingMode = normalizeStackingMode(ranksConfig.getString("multiplier-stacking", STACKING_HIGHEST));
        autoAttachPermissions = ranksConfig.getBoolean("auto-attach-permissions", false);

        ConfigurationSection ranksSection = ranksConfig.getConfigurationSection("ranks");
        if (ranksSection == null) {
            ranksSection = ranksConfig;
        }

        for (String rankName : ranksSection.getKeys(false)) {
            if (isTopLevelKey(rankName)) continue;
            ConfigurationSection rankSection = ranksSection.getConfigurationSection(rankName);
            if (rankSection == null) continue;

            try {
                Rank rank = loadRankFromSection(rankName, rankSection);
                ranks.put(rankName.toLowerCase(), rank);
            } catch (Exception e) {
                plugin.getLogger().warning("Failed to load rank '" + rankName + "': " + e.getMessage());
            }
        }

        if (!ranks.containsKey(defaultRankName.toLowerCase())) {
            plugin.getLogger().warning("Default rank '" + defaultRankName + "' not found in ranks.yml! Available: " + ranks.keySet());
        }
    }

    private static boolean isTopLevelKey(String key) {
        return key.equals("default-rank")
                || key.equals("config-version")
                || key.equals("multiplier-stacking")
                || key.equals("auto-attach-permissions");
    }

    public static String normalizeStackingMode(String raw) {
        if (raw == null) return STACKING_HIGHEST;
        String mode = raw.trim().toLowerCase();
        if (STACKING_MULTIPLY.equals(mode) || STACKING_ADD.equals(mode)) return mode;
        return STACKING_HIGHEST;
    }

    private Rank loadRankFromSection(String name, ConfigurationSection section) {
        String displayName = section.getString("display-name", name);
        int priority = section.getInt("priority", 0);

        Map<String, RankCurrencySettings> currencySettings = new LinkedHashMap<>();

        ConfigurationSection currenciesSection = section.getConfigurationSection("currencies");
        if (currenciesSection != null) {
            for (String currencyKey : currenciesSection.getKeys(false)) {
                ConfigurationSection currencySection = currenciesSection.getConfigurationSection(currencyKey);
                if (currencySection == null) continue;

                RankCurrencySettings settings = new RankCurrencySettings(
                        currencyKey,
                        currencySection.getDouble("transfer-tax", 0.05),
                        currencySection.getInt("cooldown", 0),
                        currencySection.getDouble("daily-limit", -1),
                        currencySection.getInt("request-cooldown", 60),
                        currencySection.getDouble("boss-kill-bonus", 0.0)
                );
                currencySettings.put(currencyKey.toLowerCase(), settings);
            }
        }

        Map<String, Double> multipliers = new LinkedHashMap<>();
        ConfigurationSection multipliersSection = section.getConfigurationSection("multipliers");
        if (multipliersSection != null) {
            for (String currencyKey : multipliersSection.getKeys(false)) {
                multipliers.put(currencyKey.toLowerCase(), multipliersSection.getDouble(currencyKey, 1.0));
            }
        }

        Map<String, Object> perks = new LinkedHashMap<>();
        ConfigurationSection perksSection = section.getConfigurationSection("perks");
        if (perksSection != null) {
            for (String perkKey : perksSection.getKeys(false)) {
                if (perksSection.isConfigurationSection(perkKey)) {
                    ConfigurationSection nested = perksSection.getConfigurationSection(perkKey);
                    Map<String, Object> nestedMap = new LinkedHashMap<>();
                    for (String nestedKey : nested.getKeys(false)) {
                        nestedMap.put(nestedKey, nested.get(nestedKey));
                    }
                    perks.put(perkKey, Collections.unmodifiableMap(nestedMap));
                } else {
                    perks.put(perkKey, perksSection.get(perkKey));
                }
            }
        }

        List<String> permissions = section.isList("permissions")
                ? section.getStringList("permissions")
                : Collections.emptyList();

        return new Rank(name, displayName, priority, Collections.unmodifiableMap(currencySettings),
                Collections.unmodifiableMap(multipliers), Collections.unmodifiableMap(perks), permissions);
    }

    public void reloadRanks() {
        Set<UUID> knownPlayers = new HashSet<>(playerRanks.keySet());
        loadRanks();

        for (UUID uuid : knownPlayers) {
            loadPlayerRank(uuid);
        }
    }

    public void loadPlayerRank(UUID uuid) {
        List<Rank> matched = resolveMatchedRanks(uuid);
        Rank resolved = matched.isEmpty() ? getDefaultRank() : matched.get(0);
        if (matched.isEmpty() && resolved != null) {
            matched = List.of(resolved);
        }
        matchedRanks.put(uuid, Collections.unmodifiableList(new ArrayList<>(matched)));
        if (resolved != null) {
            playerRanks.put(uuid, resolved);
        }
        refreshAttachments(uuid, resolved);
    }

    private List<Rank> resolveMatchedRanks(UUID uuid) {
        Set<String> groups = groupsFor(uuid);
        String primary = primaryGroupFor(uuid);
        List<Rank> matched = new ArrayList<>();
        Set<String> seen = new HashSet<>();
        for (String group : groups) {
            Rank rank = ranks.get(group.toLowerCase());
            if (rank != null && seen.add(rank.getName().toLowerCase())) {
                matched.add(rank);
            }
        }
        return sortByPriority(matched, primary);
    }

    private Set<String> groupsFor(UUID uuid) {
        if (plugin.getLuckPermsIntegration() != null && plugin.getLuckPermsIntegration().isEnabled()) {
            Set<String> groups = plugin.getLuckPermsIntegration().getPlayerGroups(uuid);
            if (groups != null && !groups.isEmpty()) {
                return new LinkedHashSet<>(groups);
            }
        }
        return Collections.emptySet();
    }

    private String primaryGroupFor(UUID uuid) {
        if (plugin.getLuckPermsIntegration() != null && plugin.getLuckPermsIntegration().isEnabled()) {
            return plugin.getLuckPermsIntegration().getPlayerGroup(uuid);
        }
        return null;
    }

    public static List<Rank> sortByPriority(Collection<Rank> matched, String primaryGroup) {
        List<Rank> sorted = new ArrayList<>(matched);
        sorted.sort(Comparator
                .comparingInt(Rank::getPriority).reversed()
                .thenComparing(rank -> primaryGroup != null && rank.getName().equalsIgnoreCase(primaryGroup) ? 0 : 1)
                .thenComparing(rank -> rank.getName().toLowerCase()));
        return sorted;
    }

    public static double combineMultipliers(String mode, double highestValue, Collection<Double> allValues) {
        String normalized = normalizeStackingMode(mode);
        if (STACKING_HIGHEST.equals(normalized) || allValues == null || allValues.isEmpty()) {
            return clampMultiplier(highestValue);
        }
        if (STACKING_MULTIPLY.equals(normalized)) {
            double product = 1.0;
            for (Double value : allValues) {
                product *= value == null ? 1.0 : Math.max(0.0, value);
            }
            return clampMultiplier(product);
        }
        double bonus = 0.0;
        for (Double value : allValues) {
            bonus += (value == null ? 1.0 : value) - 1.0;
        }
        return clampMultiplier(1.0 + bonus);
    }

    public static double clampMultiplier(double value) {
        if (Double.isNaN(value) || value < 0.0) return 0.0;
        return Math.min(value, MAX_STACKED_MULTIPLIER);
    }

    public Rank getPlayerRank(UUID uuid) {
        Rank cached = playerRanks.get(uuid);
        if (cached != null) {
            return cached;
        }

        loadPlayerRank(uuid);
        Rank loaded = playerRanks.get(uuid);
        return loaded != null ? loaded : getDefaultRank();
    }

    public List<Rank> getMatchedRanks(UUID uuid) {
        List<Rank> cached = matchedRanks.get(uuid);
        if (cached != null) {
            return cached;
        }
        loadPlayerRank(uuid);
        List<Rank> loaded = matchedRanks.get(uuid);
        return loaded != null ? loaded : Collections.emptyList();
    }

    public Rank getDefaultRank() {
        String fallback = defaultRankName != null ? defaultRankName : "default";
        Rank def = ranks.get(fallback.toLowerCase());
        if (def == null && !ranks.isEmpty()) {
            return ranks.values().iterator().next();
        }
        return def;
    }

    public double getTransferTaxRate(UUID uuid, String currencyType) {
        Rank rank = getPlayerRank(uuid);
        if (rank == null) return DEFAULT_TRANSFER_TAX;

        RankCurrencySettings settings = rank.getCurrencySettings(currencyType.toLowerCase());
        if (settings != null) {
            return settings.getTransferTax();
        }
        return DEFAULT_TRANSFER_TAX;
    }

    public double getCooldownMultiplier(UUID uuid) {
        Rank rank = getPlayerRank(uuid);
        return rank != null ? rank.getCooldownMultiplier() : 1.0;
    }

    public double getDailyLimitMultiplier(UUID uuid) {
        Rank rank = getPlayerRank(uuid);
        return rank != null ? rank.getDailyLimitMultiplier() : 1.0;
    }

    public boolean canBypassCombatTag(UUID uuid) {
        Rank rank = getPlayerRank(uuid);
        return rank != null && rank.canBypassCombatTag();
    }

    public double getTransferTaxRate(UUID uuid, CurrencyType currencyType) {
        return getTransferTaxRate(uuid, currencyType.name().toLowerCase());
    }

    public List<Rank> getAllRanks() {
        return new ArrayList<>(ranks.values());
    }

    public Rank getRank(String name) {
        if (name == null) return null;
        return ranks.get(name.toLowerCase());
    }

    public void removePlayerRank(UUID uuid) {
        playerRanks.remove(uuid);
        matchedRanks.remove(uuid);
        detachAttachments(uuid);
    }

    public double getMultiplier(UUID uuid, String currencyType) {
        List<Rank> matched = getMatchedRanks(uuid);
        if (matched == null || matched.isEmpty()) {
            return 1.0;
        }
        double highest = matched.get(0).getMultiplier(currencyType);
        if (STACKING_HIGHEST.equals(stackingMode)) {
            return clampMultiplier(highest);
        }
        List<Double> values = new ArrayList<>(matched.size());
        for (Rank rank : matched) {
            values.add(rank.getMultiplier(currencyType));
        }
        return combineMultipliers(stackingMode, highest, values);
    }

    public double getMultiplier(UUID uuid, CurrencyType currencyType) {
        return getMultiplier(uuid, currencyType.name().toLowerCase());
    }

    public String getDefaultRankName() {
        return defaultRankName;
    }

    public String getStackingMode() {
        return stackingMode;
    }

    public boolean isAutoAttachPermissions() {
        return autoAttachPermissions;
    }

    private void refreshAttachments(UUID uuid, Rank rank) {
        Player player = Bukkit.getPlayer(uuid);
        if (player == null || !player.isOnline()) {
            detachAttachments(uuid);
            return;
        }
        Runnable apply = () -> {
            detachAttachmentsNow(uuid);
            if (!autoAttachPermissions || rank == null || rank.getPermissions().isEmpty() || !player.isOnline()) {
                return;
            }
            PermissionAttachment attachment = player.addAttachment(plugin);
            if (attachment == null) {
                return;
            }
            for (String node : rank.getPermissions()) {
                if (node == null || node.isBlank()) continue;
                try {
                    attachment.setPermission(node.trim(), true);
                } catch (Exception e) {
                    plugin.getLogger().warning("Invalid rank permission '" + node + "' for rank '" + rank.getName() + "': " + e.getMessage());
                }
            }
            attachments.put(uuid, attachment);
        };
        if (org.demonz.dev.dzeconomy.util.FoliaAdapter.isFolia() || !Bukkit.isPrimaryThread()) {
            if (plugin.isEnabled()) {
                org.demonz.dev.dzeconomy.util.FoliaAdapter.runAtEntity(plugin, player, apply);
            }
        } else {
            apply.run();
        }
    }

    private void detachAttachments(UUID uuid) {
        PermissionAttachment attachment = attachments.get(uuid);
        if (attachment == null) {
            return;
        }
        Player player = Bukkit.getPlayer(uuid);
        if (player != null && plugin.isEnabled()
                && (org.demonz.dev.dzeconomy.util.FoliaAdapter.isFolia() || !Bukkit.isPrimaryThread())) {
            org.demonz.dev.dzeconomy.util.FoliaAdapter.runAtEntity(plugin, player, () -> detachAttachmentsNow(uuid));
            return;
        }
        detachAttachmentsNow(uuid);
    }

    private void detachAttachmentsNow(UUID uuid) {
        PermissionAttachment attachment = attachments.remove(uuid);
        if (attachment == null) {
            return;
        }
        try {
            attachment.remove();
        } catch (Exception e) {
            plugin.getLogger().warning("Failed to detach rank permissions for " + uuid + ": " + e.getMessage());
        }
    }

    public void detachAllAttachments() {
        for (UUID uuid : new ArrayList<>(attachments.keySet())) {
            detachAttachmentsNow(uuid);
        }
    }
}
