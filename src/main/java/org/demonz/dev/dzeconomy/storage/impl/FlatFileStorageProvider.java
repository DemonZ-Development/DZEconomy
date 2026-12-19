package org.demonz.dev.dzeconomy.storage.impl;

import org.demonz.dev.dzeconomy.DZEconomy;
import org.demonz.dev.dzeconomy.bank.Bank;
import org.demonz.dev.dzeconomy.currency.CurrencyType;
import org.demonz.dev.dzeconomy.data.PlayerData;
import org.demonz.dev.dzeconomy.storage.StorageProvider;
import org.demonz.dev.dzeconomy.transaction.TransactionRecord;
import org.demonz.dev.dzeconomy.transaction.TransactionType;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.util.*;
import java.util.logging.Level;

public class FlatFileStorageProvider implements StorageProvider {
    
    private final DZEconomy plugin;
    private File dataDir;
    
    private final Map<UUID, Map<String, Double>> allBalancesCache = new java.util.concurrent.ConcurrentHashMap<>();
    private volatile boolean initialLoaded = false;

    private final List<TransactionRecord> ledger = Collections.synchronizedList(new ArrayList<>());
    private volatile boolean ledgerLoaded = false;
    
    public FlatFileStorageProvider(DZEconomy plugin) {
        this.plugin = plugin;
    }
    
    @Override
    public boolean initialize() {
        dataDir = new File(plugin.getDataFolder(), "playerdata");
        if (!dataDir.exists()) {
            if (!dataDir.mkdirs()) {
                plugin.getLogger().severe("Failed to create playerdata directory!");
                return false;
            }
        }
        sweepOrphanTempFiles();
        plugin.getLogger().info("FlatFile storage initialized successfully!");
        return true;
    }

    /**
     * Removes orphaned {@code *.yml.tmp} files left behind by crashed or
     * interrupted atomic saves. Temp files are never read, so deleting them
     * is always safe.
     */
    private void sweepOrphanTempFiles() {
        File[] orphans = dataDir.listFiles((dir, name) -> name.endsWith(".yml.tmp"));
        if (orphans == null) return;
        int removed = 0;
        for (File orphan : orphans) {
            if (orphan.delete()) {
                removed++;
            } else {
                plugin.getLogger().warning("Failed to delete orphan temp file: " + orphan.getName());
            }
        }
        if (removed > 0) {
            plugin.getLogger().info("Cleaned up " + removed + " orphaned temp file(s).");
        }
    }
    
    private void ensureInitialLoad() {
        if (initialLoaded) return;
        synchronized (this) {
            if (initialLoaded) return;
            plugin.getLogger().info("Loading flatfile player balances into cache...");
            File[] files = dataDir.listFiles((dir, name) -> name.endsWith(".yml"));
            if (files != null) {
                for (File file : files) {
                    String fileName = file.getName();
                    String uuidStr = fileName.substring(0, fileName.length() - 4);
                    try {
                        UUID uuid = UUID.fromString(uuidStr);
                        YamlConfiguration yaml = YamlConfiguration.loadConfiguration(file);
                        Map<String, Double> balances = new java.util.concurrent.ConcurrentHashMap<>();
                        balances.put("money", yaml.getDouble("balances.money", 0.0));
                        balances.put("mobcoin", yaml.getDouble("balances.mobcoin", 0.0));
                        balances.put("gem", yaml.getDouble("balances.gem", 0.0));
                        allBalancesCache.put(uuid, balances);
                    } catch (IllegalArgumentException ignored) {
                    }
                }
            }
            initialLoaded = true;
            plugin.getLogger().info("Loaded " + allBalancesCache.size() + " players into flatfile cache.");
        }
    }
    
    private File getPlayerFile(UUID uuid) {
        return new File(dataDir, uuid.toString() + ".yml");
    }
    
    private File getTempFile(UUID uuid) {
        return new File(dataDir, uuid.toString() + "_" + Thread.currentThread().getId() + ".yml.tmp");
    }
    
    @Override
    public PlayerData loadPlayerData(UUID uuid) {
        File file = getPlayerFile(uuid);
        if (!file.exists()) {
            return null;
        }
        
        YamlConfiguration yaml = YamlConfiguration.loadConfiguration(file);
        PlayerData data = new PlayerData(uuid);
        
        data.setUsername(yaml.getString("username", null));
        data.setFirstJoin(yaml.getLong("first-join", 0L));
        data.setLastSeen(yaml.getLong("last-seen", 0L));
        data.setBalance(CurrencyType.MONEY, yaml.getDouble("balances.money", 0.0));
        data.setBalance(CurrencyType.MOBCOIN, yaml.getDouble("balances.mobcoin", 0.0));
        data.setBalance(CurrencyType.GEM, yaml.getDouble("balances.gem", 0.0));
        data.setMoneySent(CurrencyType.MONEY, yaml.getDouble("stats.money-sent", 0.0));
        data.setMoneyReceived(CurrencyType.MONEY, yaml.getDouble("stats.money-received", 0.0));
        data.setMoneySent(CurrencyType.MOBCOIN, yaml.getDouble("stats.mobcoin-sent", 0.0));
        data.setMoneyReceived(CurrencyType.MOBCOIN, yaml.getDouble("stats.mobcoin-received", 0.0));
        data.setMoneySent(CurrencyType.GEM, yaml.getDouble("stats.gem-sent", 0.0));
        data.setMoneyReceived(CurrencyType.GEM, yaml.getDouble("stats.gem-received", 0.0));
        
        for (CurrencyType type : CurrencyType.values()) {
            String path = "daily-limits." + type.getId();
            data.setDailySendCount(type, yaml.getLong(path + ".send-count", 0L));
            data.setDailyRequestCount(type, yaml.getLong(path + ".request-count", 0L));
            data.setDailySent(type, yaml.getDouble(path + ".sent-amount", 0.0));
        }
        
        for (CurrencyType type : CurrencyType.values()) {
            String path = "cooldowns." + type.getId();
            data.setSendCooldown(type, yaml.getLong(path + ".send-cooldown", 0L));
            data.setRequestCooldown(type, yaml.getLong(path + ".request-cooldown", 0L));
            data.setLastSendTime(type, yaml.getLong(path + ".send-time", 0L));
        }
        
        data.setDirty(false);
        
        Map<String, Double> balances = allBalancesCache.computeIfAbsent(uuid, k -> new java.util.concurrent.ConcurrentHashMap<>());
        balances.put("money", data.getBalance(CurrencyType.MONEY));
        balances.put("mobcoin", data.getBalance(CurrencyType.MOBCOIN));
        balances.put("gem", data.getBalance(CurrencyType.GEM));
        
        return data;
    }
    
    @Override
    public boolean savePlayerData(PlayerData data) {
        UUID uuid = data.getUuid();
        File file = getPlayerFile(uuid);
        File tempFile = getTempFile(uuid);
        
        YamlConfiguration yaml = new YamlConfiguration();
        
        yaml.set("username", data.getUsername());
        yaml.set("first-join", data.getFirstJoin());
        yaml.set("last-seen", data.getLastSeen());
        yaml.set("balances.money", data.getBalance(CurrencyType.MONEY));
        yaml.set("balances.mobcoin", data.getBalance(CurrencyType.MOBCOIN));
        yaml.set("balances.gem", data.getBalance(CurrencyType.GEM));
        yaml.set("stats.money-sent", data.getMoneySent(CurrencyType.MONEY));
        yaml.set("stats.money-received", data.getMoneyReceived(CurrencyType.MONEY));
        yaml.set("stats.mobcoin-sent", data.getMoneySent(CurrencyType.MOBCOIN));
        yaml.set("stats.mobcoin-received", data.getMoneyReceived(CurrencyType.MOBCOIN));
        yaml.set("stats.gem-sent", data.getMoneySent(CurrencyType.GEM));
        yaml.set("stats.gem-received", data.getMoneyReceived(CurrencyType.GEM));
        
        for (CurrencyType type : CurrencyType.values()) {
            String path = "daily-limits." + type.getId();
            yaml.set(path + ".send-count", data.getDailySendCount(type));
            yaml.set(path + ".request-count", data.getDailyRequestCount(type));
            yaml.set(path + ".sent-amount", data.getDailySent(type));
        }
        
        for (CurrencyType type : CurrencyType.values()) {
            String path = "cooldowns." + type.getId();
            yaml.set(path + ".send-cooldown", data.getSendCooldown(type));
            yaml.set(path + ".request-cooldown", data.getRequestCooldown(type));
            yaml.set(path + ".send-time", data.getLastSendTime(type));
        }
        
        try {
            yaml.save(tempFile);
        } catch (IOException e) {
            plugin.getLogger().log(Level.SEVERE, "Failed to write temp file for " + uuid, e);
            deleteTempFile(tempFile);
            return false;
        }
        
        try {
            Files.move(tempFile.toPath(), file.toPath(), StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
            data.setDirty(false);
        } catch (IOException e) {
            
            try {
                Files.move(tempFile.toPath(), file.toPath(), StandardCopyOption.REPLACE_EXISTING);
                data.setDirty(false);
            } catch (IOException ex) {
                plugin.getLogger().log(Level.SEVERE, "Failed to move temp file to final location for " + uuid, ex);
                try {
                    yaml.save(file);
                    data.setDirty(false);
                } catch (IOException ex2) {
                    plugin.getLogger().log(Level.SEVERE, "Fallback save also failed for " + uuid, ex2);
                    deleteTempFile(tempFile);
                    return false;
                }
                deleteTempFile(tempFile);
            }
        }
        
        Map<String, Double> balances = allBalancesCache.computeIfAbsent(uuid, k -> new java.util.concurrent.ConcurrentHashMap<>());
        balances.put("money", data.getBalance(CurrencyType.MONEY));
        balances.put("mobcoin", data.getBalance(CurrencyType.MOBCOIN));
        balances.put("gem", data.getBalance(CurrencyType.GEM));
        return true;
    }
    
    @Override
    public boolean playerDataExists(UUID uuid) {
        return allBalancesCache.containsKey(uuid) || getPlayerFile(uuid).exists();
    }

    @Override
    public Boolean checkPlayerDataExists(UUID uuid) {
        return playerDataExists(uuid);
    }
    
    @Override
    public void deletePlayerData(UUID uuid) {
        allBalancesCache.remove(uuid);
        File file = getPlayerFile(uuid);
        if (file.exists()) {
            if (!file.delete()) {
                plugin.getLogger().log(Level.SEVERE, "Failed to delete player data file for " + uuid);
            }
        }
        
        File tempFile = getTempFile(uuid);
        if (tempFile.exists()) {
            if (!tempFile.delete()) {
                plugin.getLogger().warning("Failed to delete temp file: " + tempFile.getAbsolutePath());
            }
        }
    }
    
    @Override
    public List<UUID> getAllPlayerUUIDs() {
        ensureInitialLoad();
        return new ArrayList<>(allBalancesCache.keySet());
    }
    
    private void deleteTempFile(File tempFile) {
        if (tempFile.exists() && !tempFile.delete()) {
            plugin.getLogger().warning("Failed to delete temp file: " + tempFile.getAbsolutePath());
        }
    }

    @Override
    public List<Map.Entry<UUID, Double>> getTopBalances(String currencyKey, int limit) {
        if (currencyKey == null) return new ArrayList<>();
        String key = currencyKey.toLowerCase();
        if (key.equals("mobcoins")) key = "mobcoin";
        if (key.equals("gems")) key = "gem";
        
        ensureInitialLoad();
        
        List<Map.Entry<UUID, Double>> result = new ArrayList<>();
        for (Map.Entry<UUID, Map<String, Double>> entry : allBalancesCache.entrySet()) {
            Double bal = entry.getValue().get(key);
            if (bal != null) {
                result.add(new AbstractMap.SimpleEntry<>(entry.getKey(), bal));
            }
        }
        
        result.sort((a, b) -> Double.compare(b.getValue(), a.getValue()));
        return getSubList(result, limit);
    }
    
    @Override
    public Double getTotalBalance(String currencyKey) {
        if (currencyKey == null) return null;
        String key = currencyKey.toLowerCase();
        if (key.equals("mobcoins")) key = "mobcoin";
        if (key.equals("gems")) key = "gem";
        ensureInitialLoad();
        double total = 0.0;
        for (Map<String, Double> balances : allBalancesCache.values()) {
            Double bal = balances.get(key);
            if (bal != null) {
                total += bal;
            }
        }
        return total;
    }

    private List<Map.Entry<UUID, Double>> getSubList(List<Map.Entry<UUID, Double>> list, int limit) {
        if (limit <= 0) {
            return new ArrayList<>();
        }
        if (list.size() <= limit) {
            return new ArrayList<>(list);
        }
        return new ArrayList<>(list.subList(0, limit));
    }

    private File getLedgerFile() {
        return new File(plugin.getDataFolder(), "transactions.yml");
    }

    private File getBanksFile() {
        return new File(plugin.getDataFolder(), "banks.yml");
    }

    @Override
    public boolean supportsBanks() {
        return true;
    }

    @Override
    public List<Bank> loadBanks() {
        List<Bank> banks = new ArrayList<>();
        File file = getBanksFile();
        if (!file.exists()) return banks;
        YamlConfiguration yaml = YamlConfiguration.loadConfiguration(file);
        ConfigurationSection root = yaml.getConfigurationSection("banks");
        if (root == null) return banks;
        for (String key : root.getKeys(false)) {
            ConfigurationSection section = root.getConfigurationSection(key);
            if (section == null) continue;
            try {
                String name = section.getString("name", key);
                UUID owner = UUID.fromString(section.getString("owner", ""));
                double balance = section.getDouble("balance", 0.0);
                long created = section.getLong("created-at", System.currentTimeMillis());
                Set<UUID> members = new LinkedHashSet<>();
                for (String member : section.getStringList("members")) {
                    try {
                        members.add(UUID.fromString(member));
                    } catch (IllegalArgumentException ignored) {
                    }
                }
                banks.add(new Bank(name, owner, balance, created, members));
            } catch (Exception e) {
                plugin.getLogger().warning("Skipping invalid bank entry '" + key + "': " + e.getMessage());
            }
        }
        return banks;
    }

    @Override
    public synchronized boolean saveBanks(Collection<Bank> banks) {
        YamlConfiguration yaml = new YamlConfiguration();
        for (Bank bank : banks) {
            String path = "banks." + bank.getKey();
            yaml.set(path + ".name", bank.getName());
            yaml.set(path + ".owner", bank.getOwner().toString());
            yaml.set(path + ".balance", bank.getBalance());
            yaml.set(path + ".created-at", bank.getCreatedAt());
            List<String> members = new ArrayList<>();
            for (UUID member : bank.getMembers()) members.add(member.toString());
            yaml.set(path + ".members", members);
        }
        File file = getBanksFile();
        File temp = new File(plugin.getDataFolder(), "banks.yml.tmp");
        try {
            yaml.save(temp);
            try {
                Files.move(temp.toPath(), file.toPath(), StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
            } catch (IOException e) {
                Files.move(temp.toPath(), file.toPath(), StandardCopyOption.REPLACE_EXISTING);
            }
            return true;
        } catch (IOException e) {
            deleteTempFile(temp);
            plugin.getLogger().log(Level.SEVERE, "Failed to save banks.yml", e);
            return false;
        }
    }

    @Override
    public synchronized boolean saveBank(Bank bank) {
        if (bank == null) return false;
        List<Bank> current = loadBanks();
        current.removeIf(existing -> existing.getKey().equals(bank.getKey()));
        current.add(bank);
        return saveBanks(current);
    }

    @Override
    public synchronized boolean deleteBank(String bankKey) {
        if (bankKey == null || bankKey.isBlank()) return false;
        String lowered = bankKey.toLowerCase(Locale.ROOT);
        List<Bank> current = loadBanks();
        current.removeIf(existing -> existing.getKey().equals(lowered));
        return saveBanks(current);
    }

    private void ensureLedgerLoaded() {
        if (ledgerLoaded) return;
        synchronized (this) {
            if (ledgerLoaded) return;
            File file = getLedgerFile();
            if (file.exists()) {
                YamlConfiguration yaml = YamlConfiguration.loadConfiguration(file);
                for (Map<?, ?> map : yaml.getMapList("transactions")) {
                    try {
                        CurrencyType currency = CurrencyType.fromString(String.valueOf(map.get("currency")));
                        if (currency == null) continue;
                        TransactionRecord record = new TransactionRecord(
                                String.valueOf(map.get("id")),
                                ((Number) map.get("timestamp")).longValue(),
                                UUID.fromString(String.valueOf(map.get("player"))),
                                map.get("counterparty") != null
                                        ? UUID.fromString(String.valueOf(map.get("counterparty"))) : null,
                                currency,
                                TransactionType.valueOf(String.valueOf(map.get("type"))),
                                ((Number) map.get("amount")).doubleValue(),
                                ((Number) map.get("balance-after")).doubleValue(),
                                map.get("detail") != null ? String.valueOf(map.get("detail")) : ""
                        );
                        ledger.add(record);
                    } catch (Exception ignored) {
                    }
                }
            }
            ledgerLoaded = true;
        }
    }

    private void saveLedger() {
        YamlConfiguration yaml = new YamlConfiguration();
        List<Map<String, Object>> serialized = new ArrayList<>();
        synchronized (ledger) {
            for (TransactionRecord record : ledger) {
                Map<String, Object> map = new LinkedHashMap<>();
                map.put("id", record.getId());
                map.put("timestamp", record.getTimestamp());
                map.put("player", record.getPlayer().toString());
                map.put("counterparty", record.getCounterparty() != null ? record.getCounterparty().toString() : null);
                map.put("currency", record.getCurrency().getId());
                map.put("type", record.getType().name());
                map.put("amount", record.getAmount());
                map.put("balance-after", record.getBalanceAfter());
                map.put("detail", record.getDetail());
                serialized.add(map);
            }
        }
        yaml.set("transactions", serialized);
        File file = getLedgerFile();
        File temp = new File(plugin.getDataFolder(), "transactions.yml.tmp");
        try {
            yaml.save(temp);
            try {
                Files.move(temp.toPath(), file.toPath(), StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
            } catch (IOException e) {
                Files.move(temp.toPath(), file.toPath(), StandardCopyOption.REPLACE_EXISTING);
            }
        } catch (IOException e) {
            deleteTempFile(temp);
            plugin.getLogger().log(Level.SEVERE, "Failed to save transaction ledger", e);
        }
    }

    @Override
    public void logTransactions(java.util.Collection<TransactionRecord> records) {
        if (records == null || records.isEmpty()) return;
        ensureLedgerLoaded();
        synchronized (ledger) {
            ledger.addAll(records);
            int max = Math.max(100, plugin.getConfigManager().getConfig()
                    .getInt("transactions.max-flatfile-entries", 10000));
            while (ledger.size() > max) {
                ledger.remove(0);
            }
        }
        saveLedger();
    }

    @Override
    public List<TransactionRecord> getTransactions(UUID player, int limit, int offset) {
        ensureLedgerLoaded();
        List<TransactionRecord> matches = new ArrayList<>();
        synchronized (ledger) {
            for (int i = ledger.size() - 1; i >= 0; i--) {
                TransactionRecord record = ledger.get(i);
                if (record.getPlayer().equals(player)) {
                    matches.add(record);
                }
            }
        }
        int from = Math.min(Math.max(0, offset), matches.size());
        int to = Math.min(matches.size(), from + Math.max(1, limit));
        return new ArrayList<>(matches.subList(from, to));
    }

    @Override
    public List<TransactionRecord> getRecentTransactions(int limit) {
        if (limit <= 0) return new ArrayList<>();
        ensureLedgerLoaded();
        List<TransactionRecord> result = new ArrayList<>();
        synchronized (ledger) {
            for (int i = ledger.size() - 1; i >= 0 && result.size() < limit; i--) {
                result.add(ledger.get(i));
            }
        }
        return result;
    }

    @Override
    public long getTransactionCount(UUID player) {
        ensureLedgerLoaded();
        long count = 0;
        synchronized (ledger) {
            for (TransactionRecord record : ledger) {
                if (record.getPlayer().equals(player)) count++;
            }
        }
        return count;
    }

    @Override
    public double getTaxCollected(String currencyKey) {
        ensureLedgerLoaded();
        double total = 0;
        synchronized (ledger) {
            for (TransactionRecord record : ledger) {
                if (record.getType() == TransactionType.TAX
                        && record.getCurrency().getId().equalsIgnoreCase(currencyKey)) {
                    total += record.getAmount();
                }
            }
        }
        return total;
    }

    @Override
    public int purgeTransactions(long beforeTimestamp) {
        ensureLedgerLoaded();
        int removed;
        synchronized (ledger) {
            int before = ledger.size();
            ledger.removeIf(record -> record.getTimestamp() < beforeTimestamp);
            removed = before - ledger.size();
        }
        if (removed > 0) saveLedger();
        return removed;
    }

    @Override
    public void close() {
        if (ledgerLoaded) {
            saveLedger();
        }
        allBalancesCache.clear();
        ledger.clear();
        initialLoaded = false;
        ledgerLoaded = false;
    }
}
