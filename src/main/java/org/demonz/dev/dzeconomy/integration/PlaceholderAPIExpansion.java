package org.demonz.dev.dzeconomy.integration;

import com.github.benmanes.caffeine.cache.Cache;
import com.github.benmanes.caffeine.cache.Caffeine;
import org.demonz.dev.dzeconomy.DZEconomy;
import org.demonz.dev.dzeconomy.bank.Bank;
import org.demonz.dev.dzeconomy.currency.CurrencyType;
import org.demonz.dev.dzeconomy.util.NumberFormatter;
import me.clip.placeholderapi.expansion.PlaceholderExpansion;
import org.bukkit.Bukkit;
import org.bukkit.OfflinePlayer;
import org.jetbrains.annotations.NotNull;

import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.TimeUnit;

public class PlaceholderAPIExpansion extends PlaceholderExpansion {
    
    private final DZEconomy plugin;
    
    private final Cache<String, String> cache = Caffeine.newBuilder()
            .expireAfterWrite(5, TimeUnit.SECONDS)
            .maximumSize(10_000)
            .build();

    private record CountEntry(long value, long fetchedAt) {
    }

    private final Map<UUID, CountEntry> transactionCounts = new ConcurrentHashMap<>();
    
    public PlaceholderAPIExpansion(DZEconomy plugin) {
        this.plugin = plugin;
    }
    
    @Override
    public @NotNull String getIdentifier() {
        return "dz";
    }
    
    @Override
    public @NotNull String getAuthor() {
        return plugin.getDescription().getAuthors().isEmpty() 
            ? "DemonZ Development" 
            : plugin.getDescription().getAuthors().get(0);
    }
    
    @Override
    public @NotNull String getVersion() {
        return plugin.getDescription().getVersion();
    }
    
    @Override
    public boolean persist() {
        return true;
    }
    
    @Override
    public String onRequest(OfflinePlayer player, @NotNull String params) {
        if (player == null) return "";
        
        String key = player.getUniqueId().toString() + ":" + params.toLowerCase();
        
        return cache.get(key, k -> computePlaceholder(player, params));
    }
    
    private double readBalance(UUID uuid, String currencyName) {
        // Cache-only: placeholders often resolve on the server thread, so this
        // must never trigger blocking storage I/O. On a miss, warm the cache
        // asynchronously and fall back to zero for this refresh.
        org.demonz.dev.dzeconomy.currency.CurrencyType type =
                org.demonz.dev.dzeconomy.currency.CurrencyType.fromString(currencyName);
        if (type == null) {
            return 0.0;
        }
        Double cached = plugin.getCurrencyManager().getCachedBalance(uuid, type);
        if (cached != null) {
            return cached;
        }
        org.demonz.dev.dzeconomy.util.FoliaAdapter.runTaskAsynchronously(plugin,
                () -> plugin.getCurrencyManager().loadPlayerData(uuid));
        return 0.0;
    }

    private String computePlaceholder(OfflinePlayer player, String params) {
        String lower = params.toLowerCase();
        UUID uuid = player.getUniqueId();
        
        switch (lower) {
            
            case "money":
            case "balance": {
                double balance = readBalance(uuid, "money");
                return NumberFormatter.formatFull(balance);
            }
            case "money_short":
            case "balance_short": {
                double balance = readBalance(uuid, "money");
                return NumberFormatter.formatShort(balance);
            }
            
            case "mobcoin":
            case "mobcoins": {
                double balance = readBalance(uuid, "mobcoin");
                return NumberFormatter.formatFull(balance);
            }
            case "mobcoin_short":
            case "mobcoins_short": {
                double balance = readBalance(uuid, "mobcoin");
                return NumberFormatter.formatShort(balance);
            }
            
            case "gem":
            case "gems": {
                double balance = readBalance(uuid, "gem");
                return NumberFormatter.formatFull(balance);
            }
            case "gem_short":
            case "gems_short": {
                double balance = readBalance(uuid, "gem");
                return NumberFormatter.formatShort(balance);
            }
            
            case "rank": {
                org.demonz.dev.dzeconomy.rank.Rank rank = plugin.getRankManager().getPlayerRank(uuid);
                return rank != null ? rank.getDisplayName() : "None";
            }
            case "rank_name": {
                org.demonz.dev.dzeconomy.rank.Rank rank = plugin.getRankManager().getPlayerRank(uuid);
                return rank != null ? rank.getName() : "none";
            }
            
            case "combat":
            case "combat_tagged": {
                if (plugin.getCombatTagManager() != null) {
                    return plugin.getCombatTagManager().isInCombat(uuid) ? "Yes" : "No";
                }
                return "No";
            }
            case "combat_time":
            case "combat_remaining": {
                if (plugin.getCombatTagManager() != null) {
                    return String.valueOf(plugin.getCombatTagManager().getRemainingCombatTime(uuid));
                }
                return "0";
            }

            case "networth":
            case "net_worth":
            case "total":
                return NumberFormatter.formatFull(readNetWorth(uuid));
            case "networth_short":
            case "net_worth_short":
                return NumberFormatter.formatShort(readNetWorth(uuid));

            case "bank_balance":
            case "bank":
                return NumberFormatter.formatFull(readBankBalance(uuid));
            case "bank_count":
            case "banks":
                return String.valueOf(readBankCount(uuid));

            case "transactions":
            case "transaction_count":
                return String.valueOf(readTransactionCount(uuid));

            default: {
                if (lower.startsWith("top_")) {
                    String top = resolveTopPlaceholder(lower);
                    if (top != null) return top;
                }
                if (lower.startsWith("position_") || lower.endsWith("_position")) {
                    String currencyName = lower.startsWith("position_")
                            ? lower.substring("position_".length())
                            : lower.substring(0, lower.length() - "_position".length());
                    CurrencyType type = CurrencyType.fromString(currencyName);
                    if (type != null) {
                        int position = plugin.getLeaderboardManager().getCachedPosition(uuid, type);
                        if (position < 0) {
                            plugin.getLeaderboardManager().refresh(type, 100);
                            return "?";
                        }
                        return String.valueOf(position);
                    }
                }

                if (lower.endsWith("_short")) {
                    String currencyName = lower.substring(0, lower.length() - 6);
                    CurrencyType type = CurrencyType.fromString(currencyName);
                    if (type == null) {
                        return null;
                    }
                    double balance = readBalance(uuid, type.getId());
                    return NumberFormatter.formatShort(balance);
                }

                CurrencyType type = CurrencyType.fromString(lower);
                if (type == null) {
                    return null;
                }
                double balance = readBalance(uuid, type.getId());
                return NumberFormatter.formatFull(balance);
            }
        }
    }

    private double readNetWorth(UUID uuid) {
        double money = readBalance(uuid, "money");
        double total = money;
        for (CurrencyType type : CurrencyType.values()) {
            if (type == CurrencyType.MONEY) continue;
            double balance = readBalance(uuid, type.getId());
            double rate = plugin.getConfigManager().getConfig().getDouble(
                    "conversion.rates." + type.getId() + "-to-money", 0.0);
            total += balance * rate;
        }
        return total;
    }

    private double readBankBalance(UUID uuid) {
        if (plugin.getBankManager() == null || !plugin.getBankManager().isEnabled()) return 0.0;
        double total = 0.0;
        for (Bank bank : plugin.getBankManager().getBanks()) {
            if (bank.isMember(uuid)) total += bank.getBalance();
        }
        return total;
    }

    private int readBankCount(UUID uuid) {
        if (plugin.getBankManager() == null || !plugin.getBankManager().isEnabled()) return 0;
        int count = 0;
        for (Bank bank : plugin.getBankManager().getBanks()) {
            if (bank.isMember(uuid)) count++;
        }
        return count;
    }

    private long readTransactionCount(UUID uuid) {
        CountEntry entry = transactionCounts.get(uuid);
        long now = System.currentTimeMillis();
        if (entry != null && now - entry.fetchedAt() < 30_000L) {
            return entry.value();
        }
        if (plugin.getTransactionManager() != null) {
            plugin.getTransactionManager().getTransactionCount(uuid).thenAccept(count ->
                    transactionCounts.put(uuid, new CountEntry(count, System.currentTimeMillis())));
        }
        return entry != null ? entry.value() : 0L;
    }

    private String resolveTopPlaceholder(String lower) {
        String[] parts = lower.split("_");
        if (parts.length < 3) return null;
        CurrencyType type = CurrencyType.fromString(parts[1]);
        if (type == null) return null;
        int position;
        try {
            position = Integer.parseInt(parts[2]);
        } catch (NumberFormatException e) {
            return null;
        }
        if (position < 1) return null;
        String suffix = parts.length >= 4 ? parts[3] : "value";

        List<Map.Entry<UUID, Double>> top = plugin.getLeaderboardManager().getCachedTop(type);
        if (top.size() < position) {
            plugin.getLeaderboardManager().refresh(type, Math.max(position, 10));
            return switch (suffix) {
                case "name" -> "—";
                default -> "0";
            };
        }
        Map.Entry<UUID, Double> entry = top.get(position - 1);
        return switch (suffix) {
            case "name" -> resolveCachedName(entry.getKey());
            case "short" -> NumberFormatter.formatShort(entry.getValue());
            case "position" -> String.valueOf(position);
            default -> NumberFormatter.formatFull(entry.getValue());
        };
    }

    private String resolveCachedName(UUID uuid) {
        org.demonz.dev.dzeconomy.data.PlayerData data =
                plugin.getCurrencyManager().getPlayerData(uuid);
        if (data != null && data.getUsername() != null && !data.getUsername().equals(uuid.toString())) {
            return data.getUsername();
        }
        @SuppressWarnings("deprecation")
        String name = Bukkit.getOfflinePlayer(uuid).getName();
        return name != null ? name : uuid.toString().substring(0, 8);
    }
    
    public void clearCache() {
        cache.invalidateAll();
    }
    
    public void removePlayerCache(java.util.UUID uuid) {
        if (uuid == null) return;
        String uuidStr = uuid.toString();
        cache.asMap().keySet().removeIf(k -> k.startsWith(uuidStr));
    }
}
