package org.demonz.dev.dzeconomy.currency;

import org.demonz.dev.dzeconomy.DZEconomy;
import org.demonz.dev.dzeconomy.data.CurrencyRequest;
import org.demonz.dev.dzeconomy.data.PlayerData;
import org.demonz.dev.dzeconomy.event.BalanceChangeEvent;
import org.demonz.dev.dzeconomy.storage.StorageProvider;
import org.demonz.dev.dzeconomy.transaction.TransactionRecord;
import org.demonz.dev.dzeconomy.transaction.TransactionType;
import org.demonz.dev.dzeconomy.util.MoneyUtil;

import org.bukkit.Bukkit;

import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.locks.ReentrantLock;
import java.util.logging.Level;

public class CurrencyManager {
    
    private final DZEconomy plugin;
    private final ConcurrentHashMap<UUID, PlayerData> playerDataCache;
    private final ConcurrentHashMap<UUID, List<CurrencyRequest>> pendingRequests;
    private final ConcurrentHashMap<UUID, ReentrantLock> playerLocks;
    private final Set<UUID> onlinePlayers = ConcurrentHashMap.newKeySet();
    
    public CurrencyManager(DZEconomy plugin) {
        this.plugin = plugin;
        this.playerDataCache = new ConcurrentHashMap<>();
        this.pendingRequests = new ConcurrentHashMap<>();
        this.playerLocks = new ConcurrentHashMap<>();
    }

    public void setPlayerOnline(UUID uuid, boolean online) {
        if (online) {
            onlinePlayers.add(uuid);
        } else {
            onlinePlayers.remove(uuid);
        }
    }

    public boolean isPlayerOnline(UUID uuid) {
        return onlinePlayers.contains(uuid);
    }
    
    private ReentrantLock getLock(UUID uuid) {
        return playerLocks.computeIfAbsent(uuid, k -> new ReentrantLock());
    }

    private boolean fireBalanceChange(UUID uuid, CurrencyType type, double oldBalance,
                                      double newBalance, double delta, TransactionType reason) {
        if (delta == 0.0) return true;
        try {
            BalanceChangeEvent event = new BalanceChangeEvent(uuid, type, oldBalance, newBalance, delta, reason);
            Bukkit.getPluginManager().callEvent(event);
            return !event.isCancelled();
        } catch (Exception e) {
            plugin.getLogger().log(Level.WARNING, "A plugin threw while handling a balance change event", e);
            return true;
        }
    }

    private void logTransaction(UUID uuid, UUID counterparty, CurrencyType type, TransactionType reason,
                                double amount, double balanceAfter, String detail) {
        if (plugin.getTransactionManager() == null) return;
        plugin.getTransactionManager().record(TransactionRecord.create(
                uuid, counterparty, type, reason, amount, balanceAfter, detail));
    }

    public int getDecimalPlaces(CurrencyType type) {
        return plugin.getConfigManager().getConfig()
                .getInt("currencies." + type.getId() + ".decimal-places", MoneyUtil.DEFAULT_SCALE);
    }
    
    private void withLock(UUID uuid, Runnable action) {
        ReentrantLock lock = getLock(uuid);
        lock.lock();
        try {
            action.run();
        } finally {
            lock.unlock();
        }
    }
    
    public void executeWithPlayerLock(UUID uuid, Runnable action) {
        withLock(uuid, action);
    }
    
    public PlayerData loadPlayerData(UUID uuid) {
        ReentrantLock lock = getLock(uuid);
        lock.lock();
        try {
            PlayerData cached = playerDataCache.get(uuid);
            if (cached != null) {
                return cached;
            }
            
            StorageProvider storage = plugin.getStorageProvider();
            PlayerData data = storage.loadPlayerData(uuid);
            if (data == null) {
                Boolean exists;
                try {
                    exists = storage.checkPlayerDataExists(uuid);
                } catch (Exception e) {
                    plugin.getLogger().warning("Failed to verify player record for " + uuid + ": " + e.getMessage());
                    exists = null;
                }
                if (exists == null) {
                    return null;
                }
                data = new PlayerData(uuid);
                data.setNewPlayer(!exists);
            } else {
                long lastSeen = data.getLastSeen();
                if (lastSeen > 0) {
                    java.time.LocalDate lastSeenDate = java.time.Instant.ofEpochMilli(lastSeen)
                            .atZone(java.time.ZoneId.systemDefault())
                            .toLocalDate();
                    java.time.LocalDate today = java.time.LocalDate.now();
                    if (today.isAfter(lastSeenDate)) {
                        for (CurrencyType type : CurrencyType.values()) {
                            data.resetDailyTransactions(type);
                        }
                    }
                }
            }
            
            playerDataCache.put(uuid, data);
            return data;
        } finally {
            lock.unlock();
        }
    }
    
    public void unloadPlayerData(UUID uuid) {
        boolean evicted = false;
        ReentrantLock lock = getLock(uuid);
        lock.lock();
        try {
            PlayerData data = playerDataCache.get(uuid);
            if (data != null) {
                if (savePlayerDataInternal(uuid)) {
                    playerDataCache.remove(uuid);
                    evicted = true;
                }
            } else {
                evicted = true;
            }
            if (evicted) {
                if (plugin.getLuckPermsIntegration() != null) {
                    plugin.getLuckPermsIntegration().removePlayer(uuid);
                }
                if (plugin.getRankManager() != null) {
                    plugin.getRankManager().removePlayerRank(uuid);
                }
            }
        } finally {
            lock.unlock();
        }
        if (evicted) {
            playerLocks.computeIfPresent(uuid, (key, existing) ->
                    (!existing.isLocked() && !existing.hasQueuedThreads()) ? null : existing);
        }
    }
    
    public PlayerData getPlayerData(UUID uuid) {
        return playerDataCache.get(uuid);
    }
    
    public boolean playerDataExists(UUID uuid) {
        return playerDataCache.containsKey(uuid) || plugin.getStorageProvider().playerDataExists(uuid);
    }
    
    public boolean addBalance(UUID uuid, CurrencyType type, double amount) {
        return addBalance(uuid, type, amount, TransactionType.PLUGIN);
    }

    public boolean addBalance(UUID uuid, CurrencyType type, double amount, TransactionType reason) {
        if (Double.isNaN(amount) || Double.isInfinite(amount) || amount < 0) return false;
        int scale = getDecimalPlaces(type);
        double maxBalance = getMaxBalance(type);
        final boolean[] success = {false};
        withLock(uuid, () -> {
            PlayerData data = loadPlayerData(uuid);
            if (data == null) return;
            double oldBalance = data.getBalance(type);
            double roundedAmount = MoneyUtil.round(amount, scale);
            double result = MoneyUtil.add(oldBalance, roundedAmount, scale);
            if (maxBalance >= 0 && result > maxBalance) {
                result = MoneyUtil.round(maxBalance, scale);
            }
            if (!fireBalanceChange(uuid, type, oldBalance, result, result - oldBalance, reason)) {
                return;
            }
            data.setBalance(type, result);
            if (result != oldBalance) {
                logTransaction(uuid, null, type, reason, result - oldBalance, result, "balance add");
            }
            success[0] = true;
        });
        return success[0];
    }

    /**
     * Reads a cached balance without touching storage. Returns {@code null}
     * when the player is not cached, so callers on hot paths (placeholders,
     * third-party hooks) never block on database I/O.
     */
    public Double getCachedBalance(UUID uuid, CurrencyType type) {
        PlayerData data = playerDataCache.get(uuid);
        return data != null ? data.getBalance(type) : null;
    }

    /**
     * Returns the balance for a known player without ever creating a record:
     * {@code null} when the player has no account. Unlike {@link #getBalance},
     * this never inserts junk rows for arbitrary names/UUIDs.
     */
    public Double peekBalance(UUID uuid, CurrencyType type) {
        PlayerData cached = playerDataCache.get(uuid);
        if (cached != null) {
            return cached.getBalance(type);
        }
        StorageProvider storage = plugin.getStorageProvider();
        boolean exists;
        try {
            exists = storage.playerDataExists(uuid);
        } catch (Exception e) {
            plugin.getLogger().warning("Failed to check player record for " + uuid + ": " + e.getMessage());
            return null;
        }
        if (!exists) {
            return null;
        }
        PlayerData data = loadPlayerData(uuid);
        return data != null ? data.getBalance(type) : null;
    }

    public boolean isCurrencyEnabled(CurrencyType type) {
        return plugin.getConfigManager().getConfig()
                .getBoolean("currencies." + type.getId() + ".enabled", true);
    }

    public double getMaxBalance(CurrencyType type) {
        return plugin.getConfigManager().getConfig()
                .getDouble("currencies." + type.getId() + ".max-balance", -1);
    }

    public double getMinTransaction(CurrencyType type) {
        return Math.max(0.0, plugin.getConfigManager().getConfig()
                .getDouble("currencies." + type.getId() + ".min-transaction", 0.0));
    }

    public String formatAmount(CurrencyType type, double amount) {
        return MoneyUtil.formatAmount(amount, getDecimalPlaces(type));
    }
    
    public boolean removeBalance(UUID uuid, CurrencyType type, double amount) {
        return removeBalance(uuid, type, amount, TransactionType.PLUGIN);
    }

    public boolean removeBalance(UUID uuid, CurrencyType type, double amount, TransactionType reason) {
        if (Double.isNaN(amount) || Double.isInfinite(amount) || amount < 0) return false;
        int scale = getDecimalPlaces(type);
        final boolean[] result = {false};
        withLock(uuid, () -> {
            PlayerData data = loadPlayerData(uuid);
            if (data == null) return;
            double balance = data.getBalance(type);
            double roundedAmount = MoneyUtil.round(amount, scale);
            if (MoneyUtil.compare(balance, roundedAmount, scale) >= 0) {
                double newBalance = MoneyUtil.subtract(balance, roundedAmount, scale);
                if (!fireBalanceChange(uuid, type, balance, newBalance, -roundedAmount, reason)) {
                    return;
                }
                data.setBalance(type, newBalance);
                if (roundedAmount != 0) {
                    logTransaction(uuid, null, type, reason, -roundedAmount, newBalance, "balance remove");
                }
                result[0] = true;
            }
        });
        return result[0];
    }
    
    public boolean setBalance(UUID uuid, CurrencyType type, double amount) {
        return setBalance(uuid, type, amount, TransactionType.ADMIN_SET);
    }

    public boolean setBalance(UUID uuid, CurrencyType type, double amount, TransactionType reason) {
        if (Double.isNaN(amount) || Double.isInfinite(amount) || amount < 0) return false;
        int scale = getDecimalPlaces(type);
        final boolean[] success = {false};
        withLock(uuid, () -> {
            PlayerData data = loadPlayerData(uuid);
            if (data == null) return;
            double oldBalance = data.getBalance(type);
            double rounded = MoneyUtil.round(amount, scale);
            if (!fireBalanceChange(uuid, type, oldBalance, rounded, rounded - oldBalance, reason)) {
                return;
            }
            data.setBalance(type, rounded);
            if (rounded != oldBalance) {
                logTransaction(uuid, null, type, reason, rounded - oldBalance, rounded,
                        "set from " + formatAmount(type, oldBalance));
            }
            success[0] = true;
        });
        return success[0];
    }
    
    public double getBalance(UUID uuid, CurrencyType type) {
        PlayerData data = loadPlayerData(uuid);
        return data != null ? data.getBalance(type) : 0.0;
    }

    public double getBalance(UUID uuid, String currencyName) {
        CurrencyType type = CurrencyType.fromString(currencyName);
        if (type == null) return 0.0;
        return getBalance(uuid, type);
    }
    
    public boolean hasBalance(UUID uuid, CurrencyType type, double amount) {
        return MoneyUtil.compare(getBalance(uuid, type), amount, getDecimalPlaces(type)) >= 0;
    }

    public boolean transfer(UUID from, UUID to, CurrencyType type, double amount) {
        return executeTransfer(from, to, type, amount, -1, true);
    }

    public boolean transfer(UUID from, UUID to, CurrencyType type, double amount, double dailyLimit) {
        return executeTransfer(from, to, type, amount, dailyLimit, true);
    }

    public boolean transferExact(UUID from, UUID to, CurrencyType type, double amount) {
        return executeTransfer(from, to, type, amount, -1, false);
    }

    private boolean executeTransfer(UUID from, UUID to, CurrencyType type, double amount,
                                    double dailyLimit, boolean applyTax) {
        if (Double.isNaN(amount) || Double.isInfinite(amount) || amount <= 0 || from.equals(to)) return false;
        int scale = getDecimalPlaces(type);
        double roundedAmount = MoneyUtil.round(amount, scale);
        if (roundedAmount <= 0) return false;
        double maxBalance = getMaxBalance(type);

        UUID first = from.compareTo(to) < 0 ? from : to;
        UUID second = from.compareTo(to) < 0 ? to : from;

        ReentrantLock lock1 = getLock(first);
        ReentrantLock lock2 = getLock(second);

        lock1.lock();
        try {
            lock2.lock();
            try {
                PlayerData fromData = loadPlayerData(from);
                PlayerData toData = loadPlayerData(to);
                if (fromData == null || toData == null) return false;

                if (MoneyUtil.compare(fromData.getBalance(type), roundedAmount, scale) < 0) return false;

                if (dailyLimit > 0) {
                    double projectedDaily = MoneyUtil.add(fromData.getDailySent(type), roundedAmount, scale);
                    if (MoneyUtil.compare(projectedDaily, dailyLimit, scale) > 0) return false;
                }

                double tax = 0.0;
                double received = roundedAmount;
                if (applyTax) {
                    double taxRate = plugin.getRankManager().getTransferTaxRate(from, type);
                    taxRate = Math.max(0.0, Math.min(1.0, taxRate));
                    tax = MoneyUtil.multiply(roundedAmount, taxRate, scale);
                    received = MoneyUtil.subtract(roundedAmount, tax, scale);
                }

                double fromOld = fromData.getBalance(type);
                double toOld = toData.getBalance(type);
                double fromNew = MoneyUtil.subtract(fromOld, roundedAmount, scale);
                double toNew = MoneyUtil.add(toOld, received, scale);
                if (maxBalance >= 0 && MoneyUtil.compare(toNew, maxBalance, scale) > 0) {
                    return false;
                }

                if (!fireBalanceChange(from, type, fromOld, fromNew, -roundedAmount, TransactionType.TRANSFER)
                        || !fireBalanceChange(to, type, toOld, toNew, received, TransactionType.TRANSFER)) {
                    return false;
                }

                fromData.setBalance(type, fromNew);
                toData.setBalance(type, toNew);
                fromData.addMoneySent(type, roundedAmount);
                toData.addMoneyReceived(type, received);

                logTransaction(from, to, type, TransactionType.TRANSFER, -roundedAmount, fromNew, "transfer out");
                logTransaction(to, from, type, TransactionType.TRANSFER, received, toNew, "transfer in");
                if (tax > 0) {
                    logTransaction(from, to, type, TransactionType.TAX, tax, fromNew, "transfer tax");
                }

                if (dailyLimit > 0) {
                    fromData.addDailySent(type, roundedAmount);
                }

                return true;
            } finally {
                lock2.unlock();
            }
        } finally {
            lock1.unlock();
        }
    }

    public boolean convert(UUID uuid, CurrencyType from, CurrencyType to, double amount) {
        if (Double.isNaN(amount) || Double.isInfinite(amount) || amount <= 0 || from == to) return false;
        int fromScale = getDecimalPlaces(from);
        int scale = getDecimalPlaces(to);
        double roundedAmount = MoneyUtil.round(amount, fromScale);
        if (roundedAmount <= 0) return false;
        double maxToBalance = getMaxBalance(to);

        final boolean[] result = {false};
        withLock(uuid, () -> {
            PlayerData data = loadPlayerData(uuid);
            if (data == null) return;
            if (MoneyUtil.compare(data.getBalance(from), roundedAmount, fromScale) < 0) return;

            double rate = plugin.getConfigManager().getConfig().getDouble(
                "conversion.rates." + from.getId() + "-to-" + to.getId(), 1.0
            );
            if (!Double.isFinite(rate) || rate <= 0) return;

            double feePercent = Math.max(0.0, Math.min(100.0,
                    plugin.getConfigManager().getConfig().getDouble("conversion.fee-percent", 0.0)));
            double converted = MoneyUtil.multiply(roundedAmount, rate, scale);
            double fee = MoneyUtil.multiply(converted, feePercent / 100.0, scale);
            double received = MoneyUtil.subtract(converted, fee, scale);
            if (received <= 0) return;

            double oldFrom = data.getBalance(from);
            double oldTo = data.getBalance(to);
            double newFrom = MoneyUtil.subtract(oldFrom, roundedAmount, fromScale);
            double newTo = MoneyUtil.add(oldTo, received, scale);
            if (maxToBalance >= 0 && MoneyUtil.compare(newTo, maxToBalance, scale) > 0) {
                return;
            }
            if (!fireBalanceChange(uuid, from, oldFrom, newFrom, -roundedAmount, TransactionType.CONVERT)
                    || !fireBalanceChange(uuid, to, oldTo, newTo, received, TransactionType.CONVERT)) {
                return;
            }

            data.setBalance(from, newFrom);
            data.setBalance(to, newTo);
            logTransaction(uuid, null, from, TransactionType.CONVERT, -roundedAmount, newFrom,
                    "convert to " + to.getId());
            logTransaction(uuid, null, to, TransactionType.CONVERT, received, newTo,
                    "convert from " + from.getId());
            if (fee > 0) {
                logTransaction(uuid, null, to, TransactionType.TAX, fee, newTo, "conversion fee");
            }
            result[0] = true;
        });
        return result[0];
    }
    
    public void addRequest(CurrencyRequest request) {
        pendingRequests.computeIfAbsent(request.getRequestedPlayerUUID(), k -> new CopyOnWriteArrayList<>())
            .add(request);
    }
    
    public boolean removeRequest(UUID requestedPlayer, CurrencyRequest request) {
        final boolean[] removed = {false};
        pendingRequests.computeIfPresent(requestedPlayer, (uuid, list) -> {
            removed[0] = list.remove(request);
            return list.isEmpty() ? null : list;
        });
        return removed[0];
    }
    
    public List<CurrencyRequest> getRequestsForPlayer(UUID uuid) {
        return new ArrayList<>(pendingRequests.getOrDefault(uuid, Collections.emptyList()));
    }
    
    public CurrencyRequest findRequest(UUID requester, UUID requested, CurrencyType type) {
        List<CurrencyRequest> requests = pendingRequests.get(requested);
        if (requests != null) {
            for (CurrencyRequest req : requests) {
                if (req.getRequesterUUID().equals(requester) && req.getCurrencyType() == type) {
                    return req;
                }
            }
        }
        return null;
    }
    
    public boolean hasPendingRequestWith(UUID player1, UUID player2) {
        
        List<CurrencyRequest> requests1 = pendingRequests.get(player2);
        if (requests1 != null) {
            for (CurrencyRequest req : requests1) {
                if (req.getRequesterUUID().equals(player1)) return true;
            }
        }
        
        List<CurrencyRequest> requests2 = pendingRequests.get(player1);
        if (requests2 != null) {
            for (CurrencyRequest req : requests2) {
                if (req.getRequesterUUID().equals(player2)) return true;
            }
        }
        return false;
    }
    
    public void savePlayerData(UUID uuid) {
        savePlayerDataInternal(uuid);
    }

    public boolean savePlayerDataWithResult(UUID uuid) {
        return savePlayerDataInternal(uuid);
    }

    private boolean savePlayerDataInternal(UUID uuid) {
        final boolean[] ok = {true};
        withLock(uuid, () -> {
            PlayerData data = playerDataCache.get(uuid);
            if (data != null && data.isDirty()) {
                try {
                    boolean saved = plugin.getStorageProvider().savePlayerData(data);
                    if (!saved) {
                        plugin.getLogger().severe("Failed to save player data for " + uuid);
                        ok[0] = false;
                    }
                } catch (Exception e) {
                    plugin.getLogger().severe("Failed to save player data for " + uuid + ": " + e.getMessage());
                    ok[0] = false;
                }
            }
        });
        return ok[0];
    }
    
    public void savePlayerDataAsync(UUID uuid) {
        org.demonz.dev.dzeconomy.util.FoliaAdapter.runTaskAsynchronously(plugin, () -> savePlayerData(uuid));
    }
    
    public void saveAllPlayersSync() {
        for (UUID uuid : new HashSet<>(playerDataCache.keySet())) {
            savePlayerData(uuid);
        }
    }
    
    public java.util.concurrent.CompletableFuture<List<Map.Entry<UUID, Double>>> getBalanceTopAsync(CurrencyType type, int limit) {
        int safeLimit = Math.max(1, limit);
        return java.util.concurrent.CompletableFuture.supplyAsync(() -> {
            List<Map.Entry<UUID, Double>> storageTop = plugin.getStorageProvider().getTopBalances(type.getId(), safeLimit);

            Map<UUID, Double> cacheSnapshot = new HashMap<>();
            for (PlayerData data : playerDataCache.values()) {
                cacheSnapshot.put(data.getUuid(), data.getBalance(type));
            }
            if (cacheSnapshot.isEmpty()) {
                return storageTop;
            }

            List<Map.Entry<UUID, Double>> merged = new ArrayList<>();
            Set<UUID> seen = new HashSet<>();
            for (Map.Entry<UUID, Double> entry : storageTop) {
                seen.add(entry.getKey());
                Double cached = cacheSnapshot.get(entry.getKey());
                double value = cached != null ? cached : entry.getValue();
                if (value > 0) {
                    merged.add(new java.util.AbstractMap.SimpleEntry<>(entry.getKey(), value));
                }
            }
            for (Map.Entry<UUID, Double> entry : cacheSnapshot.entrySet()) {
                if (!seen.contains(entry.getKey()) && entry.getValue() > 0) {
                    merged.add(new java.util.AbstractMap.SimpleEntry<>(entry.getKey(), entry.getValue()));
                }
            }
            merged.sort((a, b) -> Double.compare(b.getValue(), a.getValue()));
            return merged.size() > safeLimit ? new ArrayList<>(merged.subList(0, safeLimit)) : merged;
        });
    }
    
    public int getPendingRequestCount() {
        int count = 0;
        for (List<CurrencyRequest> requests : pendingRequests.values()) {
            count += requests.size();
        }
        return count;
    }

    public int getActiveCombatTagCount() {
        if (plugin.getCombatTagManager() != null) {
            return plugin.getCombatTagManager().getTaggedCount();
        }
        return 0;
    }

    public double getTotalCurrency(CurrencyType type) {
        int scale = getDecimalPlaces(type);
        Double stored = plugin.getStorageProvider().getTotalBalance(type.getId());
        if (stored != null) return MoneyUtil.round(stored, scale);
        double total = 0;
        for (PlayerData data : playerDataCache.values()) {
            total = MoneyUtil.add(total, data.getBalance(type), scale);
        }
        return total;
    }

    public int getCachedPlayerCount() { return playerDataCache.size(); }
    public java.util.Collection<UUID> getCachedPlayerUUIDs() { return playerDataCache.keySet(); }

    public List<CurrencyRequest> getRequestsFrom(UUID requester) {
        List<CurrencyRequest> result = new ArrayList<>();
        for (Map.Entry<UUID, List<CurrencyRequest>> entry : pendingRequests.entrySet()) {
            for (CurrencyRequest req : entry.getValue()) {
                if (req.getRequesterUUID().equals(requester)) {
                    result.add(req);
                }
            }
        }
        return result;
    }

    public List<CurrencyRequest> getRequestsTo(UUID requested) {
        return new ArrayList<>(pendingRequests.getOrDefault(requested, Collections.emptyList()));
    }

    public java.util.Set<UUID> getRequestHolders() {
        return new java.util.HashSet<>(pendingRequests.keySet());
    }

    public boolean isCombatTagged(UUID uuid) {
        if (plugin.getCombatTagManager() != null) {
            return plugin.getCombatTagManager().isCombatTagged(uuid);
        }
        return false;
    }

    public void addCombatTag(UUID uuid, long expiryTime) {
        if (plugin.getCombatTagManager() != null) {
            plugin.getCombatTagManager().addCombatTag(uuid, expiryTime);
        }
    }

    public void removeCombatTag(UUID uuid) {
        if (plugin.getCombatTagManager() != null) {
            plugin.getCombatTagManager().removeCombatTag(uuid);
        }
    }

    public void cleanupExpiredCombatTags() {
        if (plugin.getCombatTagManager() != null) {
            plugin.getCombatTagManager().cleanupExpiredCombatTags();
        }
    }

    public int getPendingRequestCount(UUID requester, CurrencyType type) {
        int count = 0;
        for (List<CurrencyRequest> requests : pendingRequests.values()) {
            for (CurrencyRequest req : requests) {
                if (req.getRequesterUUID().equals(requester) && req.getCurrencyType() == type) {
                    count++;
                }
            }
        }
        return count;
    }
}
