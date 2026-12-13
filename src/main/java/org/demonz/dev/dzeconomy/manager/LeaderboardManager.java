package org.demonz.dev.dzeconomy.manager;

import org.demonz.dev.dzeconomy.DZEconomy;
import org.demonz.dev.dzeconomy.currency.CurrencyType;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;

public class LeaderboardManager {

    private record Cached(List<Map.Entry<UUID, Double>> entries, long fetchedAt) {
    }

    private final DZEconomy plugin;
    private final Map<CurrencyType, Cached> cache = new ConcurrentHashMap<>();
    private volatile CompletableFuture<List<Map.Entry<UUID, Double>>> inFlight;

    public LeaderboardManager(DZEconomy plugin) {
        this.plugin = plugin;
    }

    private long ttlMillis() {
        return Math.max(5, plugin.getConfigManager().getConfig()
                .getLong("leaderboard.cache-seconds", 60)) * 1000L;
    }

    public CompletableFuture<List<Map.Entry<UUID, Double>>> getTop(CurrencyType type, int limit) {
        int requested = Math.max(1, limit);
        Cached cached = cache.get(type);
        if (cached != null && System.currentTimeMillis() - cached.fetchedAt() < ttlMillis()
                && cached.entries().size() >= requested) {
            List<Map.Entry<UUID, Double>> copy = new ArrayList<>(cached.entries().subList(0, requested));
            return CompletableFuture.completedFuture(copy);
        }

        int fetchSize = Math.max(requested, plugin.getConfigManager().getConfig()
                .getInt("leaderboard.cache-size", 100));
        return plugin.getCurrencyManager().getBalanceTopAsync(type, fetchSize).thenApply(entries -> {
            cache.put(type, new Cached(new ArrayList<>(entries), System.currentTimeMillis()));
            int to = Math.min(entries.size(), requested);
            return new ArrayList<>(entries.subList(0, to));
        });
    }

    public int getCachedPosition(UUID uuid, CurrencyType type) {
        Cached cached = cache.get(type);
        if (cached == null) return -1;
        List<Map.Entry<UUID, Double>> entries = cached.entries();
        for (int i = 0; i < entries.size(); i++) {
            if (entries.get(i).getKey().equals(uuid)) return i + 1;
        }
        return -1;
    }

    public Double getCachedTopBalance(CurrencyType type) {
        Cached cached = cache.get(type);
        if (cached == null || cached.entries().isEmpty()) return null;
        return cached.entries().get(0).getValue();
    }

    public List<Map.Entry<UUID, Double>> getCachedTop(CurrencyType type) {
        Cached cached = cache.get(type);
        return cached == null ? List.of() : new ArrayList<>(cached.entries());
    }

    public void refresh(CurrencyType type, int size) {
        getTop(type, size);
    }

    public void invalidate() {
        cache.clear();
    }

    public void shutdown() {
        cache.clear();
        if (inFlight != null) {
            inFlight.cancel(true);
            inFlight = null;
        }
    }
}
