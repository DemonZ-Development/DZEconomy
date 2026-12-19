package org.demonz.dev.dzeconomy.storage.impl;

import com.zaxxer.hikari.HikariConfig;
import com.zaxxer.hikari.HikariDataSource;
import org.demonz.dev.dzeconomy.DZEconomy;
import org.demonz.dev.dzeconomy.bank.Bank;
import org.demonz.dev.dzeconomy.currency.CurrencyType;
import org.demonz.dev.dzeconomy.data.PlayerData;
import org.demonz.dev.dzeconomy.storage.StorageProvider;
import org.demonz.dev.dzeconomy.transaction.TransactionRecord;
import org.demonz.dev.dzeconomy.transaction.TransactionType;
import org.bukkit.configuration.file.FileConfiguration;

import java.sql.*;
import java.util.*;
import java.util.logging.Level;

public class MySQLStorageProvider implements StorageProvider {
    
    private final DZEconomy plugin;
    private HikariDataSource dataSource;
    
    public MySQLStorageProvider(DZEconomy plugin) {
        this.plugin = plugin;
    }
    
    @Override
    public boolean initialize() {
        try {
            FileConfiguration config = plugin.getConfigManager().getConfig();
            String host = org.demonz.dev.dzeconomy.util.EnvResolver.resolve(config.getString("storage.mysql.host", "localhost"));
            int port = config.getInt("storage.mysql.port", 3306);
            String database = org.demonz.dev.dzeconomy.util.EnvResolver.resolve(config.getString("storage.mysql.database", "dzeconomy"));
            String username = org.demonz.dev.dzeconomy.util.EnvResolver.resolve(config.getString("storage.mysql.username", "root"));
            String password = org.demonz.dev.dzeconomy.util.EnvResolver.resolve(config.getString("storage.mysql.password", "password"));
            boolean useSSL = config.getBoolean("storage.mysql.use-ssl", false);
            int poolSize = Math.max(1, config.getInt("storage.mysql.pool-size", 10));

            HikariConfig hc = new HikariConfig();
            hc.setJdbcUrl(String.format("jdbc:mysql://%s:%d/%s?useSSL=%s&allowPublicKeyRetrieval=true&useUnicode=true&characterEncoding=UTF-8",
                host, port, database, useSSL));
            hc.setUsername(username);
            hc.setPassword(password);
            hc.setMaximumPoolSize(poolSize);
            hc.setMinimumIdle(Math.min(2, poolSize));
            hc.setConnectionTimeout(10000);
            hc.setIdleTimeout(300000);
            hc.setMaxLifetime(600000);
            hc.setPoolName("DZEconomy-MySQL");
            hc.setConnectionInitSql("SET NAMES utf8mb4");

            dataSource = new HikariDataSource(hc);

            try (Connection conn = dataSource.getConnection()) {
                createTables(conn);
            }
            plugin.getLogger().info("MySQL storage initialized successfully!");
            return true;
        } catch (Exception e) {
            plugin.getLogger().log(Level.SEVERE, "Failed to initialize MySQL storage", e);
            close();
            return false;
        }
    }
    
    private void createTables(Connection conn) throws SQLException {
        try (Statement stmt = conn.createStatement()) {
            stmt.executeUpdate(
                "CREATE TABLE IF NOT EXISTS dze_players (" +
                "uuid VARCHAR(36) PRIMARY KEY, " +
                "username VARCHAR(16), " +
                "first_join BIGINT, " +
                "last_seen BIGINT, " +
                "money_balance DECIMAL(19,4) DEFAULT 0, " +
                "mobcoin_balance DECIMAL(19,4) DEFAULT 0, " +
                "gem_balance DECIMAL(19,4) DEFAULT 0, " +
                "money_sent DOUBLE DEFAULT 0, " +
                "money_received DOUBLE DEFAULT 0, " +
                "mobcoin_sent DOUBLE DEFAULT 0, " +
                "mobcoin_received DOUBLE DEFAULT 0, " +
                "gem_sent DOUBLE DEFAULT 0, " +
                "gem_received DOUBLE DEFAULT 0)"
            );
            stmt.executeUpdate(
                "CREATE TABLE IF NOT EXISTS dze_daily_limits (" +
                "uuid VARCHAR(36), " +
                "currency_type VARCHAR(16), " +
                "send_count BIGINT DEFAULT 0, " +
                "request_count BIGINT DEFAULT 0, " +
                "sent_amount DOUBLE DEFAULT 0, " +
                "PRIMARY KEY (uuid, currency_type), " +
                "FOREIGN KEY (uuid) REFERENCES dze_players(uuid) ON DELETE CASCADE)"
            );
            stmt.executeUpdate(
                "CREATE TABLE IF NOT EXISTS dze_cooldowns (" +
                "uuid VARCHAR(36), " +
                "currency_type VARCHAR(16), " +
                "send_cooldown BIGINT DEFAULT 0, " +
                "request_cooldown BIGINT DEFAULT 0, " +
                "send_time BIGINT DEFAULT 0, " +
                "PRIMARY KEY (uuid, currency_type), " +
                "FOREIGN KEY (uuid) REFERENCES dze_players(uuid) ON DELETE CASCADE)"
            );

            addIndexIfMissing(conn, "dze_players", "idx_dze_players_money", "money_balance");
            addIndexIfMissing(conn, "dze_players", "idx_dze_players_mobcoin", "mobcoin_balance");
            addIndexIfMissing(conn, "dze_players", "idx_dze_players_gem", "gem_balance");

            stmt.executeUpdate(
                "CREATE TABLE IF NOT EXISTS dze_transactions (" +
                "id VARCHAR(36) PRIMARY KEY, " +
                "player_uuid VARCHAR(36) NOT NULL, " +
                "counterparty_uuid VARCHAR(36), " +
                "currency_type VARCHAR(16) NOT NULL, " +
                "tx_type VARCHAR(32) NOT NULL, " +
                "amount DOUBLE NOT NULL, " +
                "balance_after DOUBLE NOT NULL, " +
                "timestamp BIGINT NOT NULL, " +
                "detail VARCHAR(255), " +
                "KEY idx_dze_tx_player (player_uuid, timestamp), " +
                "KEY idx_dze_tx_time (timestamp), " +
                "KEY idx_dze_tx_type (tx_type))"
            );

            stmt.executeUpdate(
                "CREATE TABLE IF NOT EXISTS dze_banks (" +
                "bank_key VARCHAR(64) PRIMARY KEY, " +
                "name VARCHAR(64) NOT NULL, " +
                "owner_uuid VARCHAR(36) NOT NULL, " +
                "balance DOUBLE NOT NULL DEFAULT 0, " +
                "created_at BIGINT NOT NULL DEFAULT 0)"
            );
            stmt.executeUpdate(
                "CREATE TABLE IF NOT EXISTS dze_bank_members (" +
                "bank_key VARCHAR(64) NOT NULL, " +
                "member_uuid VARCHAR(36) NOT NULL, " +
                "PRIMARY KEY (bank_key, member_uuid), " +
                "KEY idx_dze_bank_members_bank (bank_key), " +
                "CONSTRAINT fk_dze_bank_members_bank FOREIGN KEY (bank_key) REFERENCES dze_banks(bank_key) ON DELETE CASCADE)"
            );

            addColumnIfMissing(conn, "dze_daily_limits", "sent_amount", "DOUBLE DEFAULT 0");
            addColumnIfMissing(conn, "dze_cooldowns", "send_time", "BIGINT DEFAULT 0");
        }
    }

    private void addColumnIfMissing(Connection conn, String table, String column, String definition) throws SQLException {
        try (Statement stmt = conn.createStatement()) {
            stmt.executeUpdate("ALTER TABLE " + table + " ADD COLUMN " + column + " " + definition);
        } catch (SQLException e) {
            if (e.getErrorCode() != 1060) {
                plugin.getLogger().log(Level.WARNING,
                        "Could not add column " + column + " to " + table, e);
            }
        }
    }

    private void addIndexIfMissing(Connection conn, String table, String indexName, String column) throws SQLException {
        try (PreparedStatement ps = conn.prepareStatement(
                "SELECT 1 FROM information_schema.statistics WHERE table_schema = DATABASE() AND table_name = ? AND index_name = ?")) {
            ps.setString(1, table);
            ps.setString(2, indexName);
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) return;
            }
        }
        try (Statement stmt = conn.createStatement()) {
            stmt.executeUpdate("CREATE INDEX " + indexName + " ON " + table + " (" + column + ")");
        } catch (SQLException e) {
            if (e.getErrorCode() != 1061) {
                plugin.getLogger().log(Level.WARNING,
                        "Could not create index " + indexName + " on " + table, e);
            }
        }
    }
    
    @Override
    public PlayerData loadPlayerData(UUID uuid) {
        try (Connection conn = dataSource.getConnection()) {
            PlayerData data = new PlayerData(uuid);
            boolean found = false;
            
            try (PreparedStatement stmt = conn.prepareStatement(
                    "SELECT * FROM dze_players WHERE uuid = ?")) {
                stmt.setString(1, uuid.toString());
                try (ResultSet rs = stmt.executeQuery()) {
                    if (rs.next()) {
                        found = true;
                        data.setUsername(rs.getString("username"));
                        data.setFirstJoin(rs.getLong("first_join"));
                        data.setLastSeen(rs.getLong("last_seen"));
                        data.setBalance(CurrencyType.MONEY, rs.getDouble("money_balance"));
                        data.setBalance(CurrencyType.MOBCOIN, rs.getDouble("mobcoin_balance"));
                        data.setBalance(CurrencyType.GEM, rs.getDouble("gem_balance"));
                        data.setMoneySent(CurrencyType.MONEY, rs.getDouble("money_sent"));
                        data.setMoneyReceived(CurrencyType.MONEY, rs.getDouble("money_received"));
                        data.setMoneySent(CurrencyType.MOBCOIN, rs.getDouble("mobcoin_sent"));
                        data.setMoneyReceived(CurrencyType.MOBCOIN, rs.getDouble("mobcoin_received"));
                        data.setMoneySent(CurrencyType.GEM, rs.getDouble("gem_sent"));
                        data.setMoneyReceived(CurrencyType.GEM, rs.getDouble("gem_received"));
                    }
                }
            }
            
            if (!found) {
                return null;
            }
            
            loadDailyLimits(conn, data);
            loadCooldowns(conn, data);
            data.setDirty(false);
            return data;
        } catch (SQLException e) {
            plugin.getLogger().log(Level.SEVERE, "Failed to load player data for " + uuid, e);
            return null;
        }
    }
    
    private void loadDailyLimits(Connection conn, PlayerData data) throws SQLException {
        try (PreparedStatement stmt = conn.prepareStatement(
                "SELECT currency_type, send_count, request_count, sent_amount FROM dze_daily_limits WHERE uuid = ?")) {
            stmt.setString(1, data.getUuid().toString());
            try (ResultSet rs = stmt.executeQuery()) {
                while (rs.next()) {
                    CurrencyType type = CurrencyType.fromString(rs.getString("currency_type"));
                    if (type != null) {
                        data.setDailySendCount(type, rs.getLong("send_count"));
                        data.setDailyRequestCount(type, rs.getLong("request_count"));
                        data.setDailySent(type, rs.getDouble("sent_amount"));
                    }
                }
            }
        }
    }
    
    private void loadCooldowns(Connection conn, PlayerData data) throws SQLException {
        try (PreparedStatement stmt = conn.prepareStatement(
                "SELECT currency_type, send_cooldown, request_cooldown, send_time FROM dze_cooldowns WHERE uuid = ?")) {
            stmt.setString(1, data.getUuid().toString());
            try (ResultSet rs = stmt.executeQuery()) {
                while (rs.next()) {
                    CurrencyType type = CurrencyType.fromString(rs.getString("currency_type"));
                    if (type != null) {
                        data.setSendCooldown(type, rs.getLong("send_cooldown"));
                        data.setRequestCooldown(type, rs.getLong("request_cooldown"));
                        data.setLastSendTime(type, rs.getLong("send_time"));
                    }
                }
            }
        }
    }
    
    @Override
    public boolean savePlayerData(PlayerData data) {
        try (Connection conn = dataSource.getConnection()) {
            conn.setAutoCommit(false);
            try {
                savePlayerMain(conn, data);
                saveDailyLimits(conn, data);
                saveCooldowns(conn, data);
                conn.commit();
                data.setDirty(false);
                return true;
            } catch (SQLException e) {
                try {
                    conn.rollback();
                } catch (SQLException ex) {
                    plugin.getLogger().log(Level.SEVERE, "Failed to rollback transaction", ex);
                }
                plugin.getLogger().log(Level.SEVERE, "Failed to save player data for " + data.getUuid(), e);
                return false;
            } finally {
                try {
                    conn.setAutoCommit(true);
                } catch (SQLException ignored) {
                    // Safe to ignore: the connection is closed by try-with-resources right after.
                }
            }
        } catch (SQLException e) {
            plugin.getLogger().log(Level.SEVERE, "Failed to save player data for " + data.getUuid(), e);
            return false;
        }
    }
    
    private void savePlayerMain(Connection conn, PlayerData data) throws SQLException {
        try (PreparedStatement stmt = conn.prepareStatement(
                "INSERT INTO dze_players (uuid, username, first_join, last_seen, " +
                "money_balance, mobcoin_balance, gem_balance, " +
                "money_sent, money_received, mobcoin_sent, mobcoin_received, gem_sent, gem_received) " +
                "VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?) " +
                "ON DUPLICATE KEY UPDATE " +
                "username=VALUES(username), first_join=VALUES(first_join), last_seen=VALUES(last_seen), " +
                "money_balance=VALUES(money_balance), mobcoin_balance=VALUES(mobcoin_balance), gem_balance=VALUES(gem_balance), " +
                "money_sent=VALUES(money_sent), money_received=VALUES(money_received), " +
                "mobcoin_sent=VALUES(mobcoin_sent), mobcoin_received=VALUES(mobcoin_received), " +
                "gem_sent=VALUES(gem_sent), gem_received=VALUES(gem_received)")) {
            
            stmt.setString(1, data.getUuid().toString());
            stmt.setString(2, data.getUsername());
            stmt.setLong(3, data.getFirstJoin());
            stmt.setLong(4, data.getLastSeen());
            stmt.setDouble(5, data.getBalance(CurrencyType.MONEY));
            stmt.setDouble(6, data.getBalance(CurrencyType.MOBCOIN));
            stmt.setDouble(7, data.getBalance(CurrencyType.GEM));
            stmt.setDouble(8, data.getMoneySent(CurrencyType.MONEY));
            stmt.setDouble(9, data.getMoneyReceived(CurrencyType.MONEY));
            stmt.setDouble(10, data.getMoneySent(CurrencyType.MOBCOIN));
            stmt.setDouble(11, data.getMoneyReceived(CurrencyType.MOBCOIN));
            stmt.setDouble(12, data.getMoneySent(CurrencyType.GEM));
            stmt.setDouble(13, data.getMoneyReceived(CurrencyType.GEM));
            stmt.executeUpdate();
        }
    }
    
    private void saveDailyLimits(Connection conn, PlayerData data) throws SQLException {
        try (PreparedStatement stmt = conn.prepareStatement(
                "INSERT INTO dze_daily_limits (uuid, currency_type, send_count, request_count, sent_amount) " +
                "VALUES (?, ?, ?, ?, ?) ON DUPLICATE KEY UPDATE " +
                "send_count=VALUES(send_count), request_count=VALUES(request_count), sent_amount=VALUES(sent_amount)")) {
            for (CurrencyType type : CurrencyType.values()) {
                stmt.setString(1, data.getUuid().toString());
                stmt.setString(2, type.getId());
                stmt.setLong(3, data.getDailySendCount(type));
                stmt.setLong(4, data.getDailyRequestCount(type));
                stmt.setDouble(5, data.getDailySent(type));
                stmt.addBatch();
            }
            stmt.executeBatch();
        }
    }
    
    private void saveCooldowns(Connection conn, PlayerData data) throws SQLException {
        try (PreparedStatement stmt = conn.prepareStatement(
                "INSERT INTO dze_cooldowns (uuid, currency_type, send_cooldown, request_cooldown, send_time) " +
                "VALUES (?, ?, ?, ?, ?) ON DUPLICATE KEY UPDATE " +
                "send_cooldown=VALUES(send_cooldown), request_cooldown=VALUES(request_cooldown), send_time=VALUES(send_time)")) {
            for (CurrencyType type : CurrencyType.values()) {
                stmt.setString(1, data.getUuid().toString());
                stmt.setString(2, type.getId());
                stmt.setLong(3, data.getSendCooldown(type));
                stmt.setLong(4, data.getRequestCooldown(type));
                stmt.setLong(5, data.getLastSendTime(type));
                stmt.addBatch();
            }
            stmt.executeBatch();
        }
    }
    
    @Override
    public boolean playerDataExists(UUID uuid) {
        return Boolean.TRUE.equals(checkPlayerDataExists(uuid));
    }

    @Override
    public Boolean checkPlayerDataExists(UUID uuid) {
        try (Connection conn = dataSource.getConnection();
             PreparedStatement stmt = conn.prepareStatement("SELECT 1 FROM dze_players WHERE uuid = ?")) {
            stmt.setString(1, uuid.toString());
            try (ResultSet rs = stmt.executeQuery()) {
                return rs.next();
            }
        } catch (SQLException e) {
            plugin.getLogger().log(Level.SEVERE, "Failed to check player data for " + uuid, e);
            return null;
        }
    }
    
    @Override
    public void deletePlayerData(UUID uuid) {
        try (Connection conn = dataSource.getConnection();
             PreparedStatement stmt = conn.prepareStatement("DELETE FROM dze_players WHERE uuid = ?")) {
            stmt.setString(1, uuid.toString());
            stmt.executeUpdate();
        } catch (SQLException e) {
            plugin.getLogger().log(Level.SEVERE, "Failed to delete player data for " + uuid, e);
        }
    }
    
    @Override
    public List<UUID> getAllPlayerUUIDs() {
        List<UUID> uuids = new ArrayList<>();
        try (Connection conn = dataSource.getConnection();
             PreparedStatement stmt = conn.prepareStatement("SELECT uuid FROM dze_players");
             ResultSet rs = stmt.executeQuery()) {
            while (rs.next()) {
                uuids.add(UUID.fromString(rs.getString("uuid")));
            }
        } catch (SQLException e) {
            plugin.getLogger().log(Level.SEVERE, "Failed to get all player UUIDs", e);
        }
        return uuids;
    }
    
    @Override
    public List<Map.Entry<UUID, Double>> getTopBalances(String currencyKey, int limit) {
        String column = getBalanceColumn(currencyKey);
        if (column == null) return Collections.emptyList();
        List<Map.Entry<UUID, Double>> result = new ArrayList<>();
        try (Connection conn = dataSource.getConnection();
             PreparedStatement stmt = conn.prepareStatement(
                     "SELECT uuid, " + column + " FROM dze_players ORDER BY " + column + " DESC LIMIT ?")) {
            stmt.setInt(1, Math.max(1, limit));
            try (ResultSet rs = stmt.executeQuery()) {
                while (rs.next()) {
                    UUID uuid = UUID.fromString(rs.getString("uuid"));
                    double balance = rs.getDouble(column);
                    result.add(new AbstractMap.SimpleEntry<>(uuid, balance));
                }
            }
        } catch (SQLException e) {
            plugin.getLogger().log(Level.SEVERE, "Failed to get top balances", e);
        }
        return result;
    }

    private String getBalanceColumn(String currencyKey) {
        if (currencyKey == null) return null;
        switch (currencyKey.toLowerCase()) {
            case "money": return "money_balance";
            case "mobcoin": case "mobcoins": return "mobcoin_balance";
            case "gem": case "gems": return "gem_balance";
            default: return null;
        }
    }

    @Override
    public Double getTotalBalance(String currencyKey) {
        String column = getBalanceColumn(currencyKey);
        if (column == null) return null;
        try (Connection conn = dataSource.getConnection();
             PreparedStatement stmt = conn.prepareStatement(
                     "SELECT COALESCE(SUM(" + column + "), 0) FROM dze_players")) {
            try (ResultSet rs = stmt.executeQuery()) {
                return rs.next() ? rs.getDouble(1) : 0.0;
            }
        } catch (SQLException e) {
            plugin.getLogger().log(Level.SEVERE, "Failed to sum balances for " + currencyKey, e);
            return null;
        }
    }

    @Override
    public void logTransactions(java.util.Collection<TransactionRecord> records) {
        if (records == null || records.isEmpty()) return;
        try (Connection conn = dataSource.getConnection()) {
            conn.setAutoCommit(false);
            try (PreparedStatement stmt = conn.prepareStatement(
                    "INSERT IGNORE INTO dze_transactions (id, player_uuid, counterparty_uuid, currency_type, tx_type, " +
                    "amount, balance_after, timestamp, detail) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)")) {
                for (TransactionRecord record : records) {
                    stmt.setString(1, record.getId());
                    stmt.setString(2, record.getPlayer().toString());
                    stmt.setString(3, record.getCounterparty() != null ? record.getCounterparty().toString() : null);
                    stmt.setString(4, record.getCurrency().getId());
                    stmt.setString(5, record.getType().name());
                    stmt.setDouble(6, record.getAmount());
                    stmt.setDouble(7, record.getBalanceAfter());
                    stmt.setLong(8, record.getTimestamp());
                    String detail = record.getDetail();
                    if (detail != null && detail.length() > 255) {
                        detail = detail.substring(0, 255);
                    }
                    stmt.setString(9, detail);
                    stmt.addBatch();
                }
                stmt.executeBatch();
                conn.commit();
            } catch (SQLException e) {
                conn.rollback();
                throw e;
            } finally {
                conn.setAutoCommit(true);
            }
        } catch (SQLException e) {
            plugin.getLogger().log(Level.SEVERE, "Failed to write transaction ledger", e);
        }
    }

    @Override
    public List<TransactionRecord> getTransactions(UUID player, int limit, int offset) {
        List<TransactionRecord> result = new ArrayList<>();
        try (Connection conn = dataSource.getConnection();
             PreparedStatement stmt = conn.prepareStatement(
                     "SELECT * FROM dze_transactions WHERE player_uuid = ? ORDER BY timestamp DESC LIMIT ? OFFSET ?")) {
            stmt.setString(1, player.toString());
            stmt.setInt(2, Math.max(1, limit));
            stmt.setInt(3, Math.max(0, offset));
            try (ResultSet rs = stmt.executeQuery()) {
                while (rs.next()) result.add(readTransaction(rs));
            }
        } catch (SQLException e) {
            plugin.getLogger().log(Level.SEVERE, "Failed to read transaction history for " + player, e);
        }
        return result;
    }

    @Override
    public List<TransactionRecord> getRecentTransactions(int limit) {
        List<TransactionRecord> result = new ArrayList<>();
        try (Connection conn = dataSource.getConnection();
             PreparedStatement stmt = conn.prepareStatement(
                     "SELECT * FROM dze_transactions ORDER BY timestamp DESC LIMIT ?")) {
            stmt.setInt(1, Math.max(1, limit));
            try (ResultSet rs = stmt.executeQuery()) {
                while (rs.next()) result.add(readTransaction(rs));
            }
        } catch (SQLException e) {
            plugin.getLogger().log(Level.SEVERE, "Failed to read recent transactions", e);
        }
        return result;
    }

    @Override
    public long getTransactionCount(UUID player) {
        try (Connection conn = dataSource.getConnection();
             PreparedStatement stmt = conn.prepareStatement(
                     "SELECT COUNT(*) FROM dze_transactions WHERE player_uuid = ?")) {
            stmt.setString(1, player.toString());
            try (ResultSet rs = stmt.executeQuery()) {
                return rs.next() ? rs.getLong(1) : 0L;
            }
        } catch (SQLException e) {
            return 0L;
        }
    }

    @Override
    public double getTaxCollected(String currencyKey) {
        try (Connection conn = dataSource.getConnection();
             PreparedStatement stmt = conn.prepareStatement(
                     "SELECT COALESCE(SUM(amount), 0) FROM dze_transactions WHERE tx_type = ? AND currency_type = ?")) {
            stmt.setString(1, TransactionType.TAX.name());
            stmt.setString(2, currencyKey);
            try (ResultSet rs = stmt.executeQuery()) {
                return rs.next() ? rs.getDouble(1) : 0.0;
            }
        } catch (SQLException e) {
            return 0.0;
        }
    }

    @Override
    public int purgeTransactions(long beforeTimestamp) {
        try (Connection conn = dataSource.getConnection();
             PreparedStatement stmt = conn.prepareStatement(
                     "DELETE FROM dze_transactions WHERE timestamp < ?")) {
            stmt.setLong(1, beforeTimestamp);
            return stmt.executeUpdate();
        } catch (SQLException e) {
            plugin.getLogger().log(Level.WARNING, "Failed to purge transactions", e);
            return -1;
        }
    }

    private TransactionRecord readTransaction(ResultSet rs) throws SQLException {
        UUID counterparty = rs.getString("counterparty_uuid") != null
                ? UUID.fromString(rs.getString("counterparty_uuid")) : null;
        TransactionType type;
        try {
            type = TransactionType.valueOf(rs.getString("tx_type"));
        } catch (IllegalArgumentException e) {
            type = TransactionType.PLUGIN;
        }
        CurrencyType currency = CurrencyType.fromString(rs.getString("currency_type"));
        return new TransactionRecord(
                rs.getString("id"),
                rs.getLong("timestamp"),
                UUID.fromString(rs.getString("player_uuid")),
                counterparty,
                currency != null ? currency : CurrencyType.MONEY,
                type,
                rs.getDouble("amount"),
                rs.getDouble("balance_after"),
                rs.getString("detail")
        );
    }

    @Override
    public boolean supportsBanks() {
        return true;
    }

    @Override
    public List<Bank> loadBanks() {
        List<Bank> banks = new ArrayList<>();
        try (Connection connection = dataSource.getConnection()) {
            Map<String, Set<UUID>> membersByBank = new HashMap<>();
            try (Statement stmt = connection.createStatement();
                 ResultSet rs = stmt.executeQuery("SELECT bank_key, member_uuid FROM dze_bank_members")) {
                while (rs.next()) {
                    try {
                        membersByBank.computeIfAbsent(rs.getString("bank_key"), k -> new LinkedHashSet<>())
                                .add(UUID.fromString(rs.getString("member_uuid")));
                    } catch (IllegalArgumentException ignored) {
                    }
                }
            }
            try (Statement stmt = connection.createStatement();
                 ResultSet rs = stmt.executeQuery("SELECT bank_key, name, owner_uuid, balance, created_at FROM dze_banks")) {
                while (rs.next()) {
                    try {
                        String key = rs.getString("bank_key");
                        banks.add(new Bank(
                                rs.getString("name"),
                                UUID.fromString(rs.getString("owner_uuid")),
                                rs.getDouble("balance"),
                                rs.getLong("created_at"),
                                membersByBank.getOrDefault(key, Collections.emptySet())));
                    } catch (Exception e) {
                        plugin.getLogger().warning("Skipping invalid bank row: " + e.getMessage());
                    }
                }
            }
        } catch (SQLException e) {
            plugin.getLogger().log(Level.SEVERE, "Failed to load banks", e);
        }
        return banks;
    }

    @Override
    public boolean saveBanks(Collection<Bank> banks) {
        try (Connection connection = dataSource.getConnection()) {
            boolean previousAutoCommit = connection.getAutoCommit();
            connection.setAutoCommit(false);
            try {
                try (Statement stmt = connection.createStatement()) {
                    stmt.executeUpdate("DELETE FROM dze_bank_members");
                    stmt.executeUpdate("DELETE FROM dze_banks");
                }
                try (PreparedStatement stmt = connection.prepareStatement(
                        "INSERT INTO dze_banks (bank_key, name, owner_uuid, balance, created_at) VALUES (?, ?, ?, ?, ?)")) {
                    for (Bank bank : banks) {
                        stmt.setString(1, bank.getKey());
                        stmt.setString(2, bank.getName());
                        stmt.setString(3, bank.getOwner().toString());
                        stmt.setDouble(4, bank.getBalance());
                        stmt.setLong(5, bank.getCreatedAt());
                        stmt.addBatch();
                    }
                    stmt.executeBatch();
                }
                try (PreparedStatement stmt = connection.prepareStatement(
                        "INSERT INTO dze_bank_members (bank_key, member_uuid) VALUES (?, ?)")) {
                    for (Bank bank : banks) {
                        for (UUID member : bank.getMembers()) {
                            stmt.setString(1, bank.getKey());
                            stmt.setString(2, member.toString());
                            stmt.addBatch();
                        }
                    }
                    stmt.executeBatch();
                }
                connection.commit();
                return true;
            } catch (SQLException e) {
                connection.rollback();
                throw e;
            } finally {
                connection.setAutoCommit(previousAutoCommit);
            }
        } catch (SQLException e) {
            plugin.getLogger().log(Level.SEVERE, "Failed to save banks", e);
            return false;
        }
    }

    @Override
    public boolean saveBank(Bank bank) {
        if (bank == null) return false;
        try (Connection connection = dataSource.getConnection()) {
            boolean previousAutoCommit = connection.getAutoCommit();
            connection.setAutoCommit(false);
            try {
                try (PreparedStatement stmt = connection.prepareStatement(
                        "INSERT INTO dze_banks (bank_key, name, owner_uuid, balance, created_at) VALUES (?, ?, ?, ?, ?) " +
                        "ON DUPLICATE KEY UPDATE name=VALUES(name), owner_uuid=VALUES(owner_uuid), " +
                        "balance=VALUES(balance), created_at=VALUES(created_at)")) {
                    stmt.setString(1, bank.getKey());
                    stmt.setString(2, bank.getName());
                    stmt.setString(3, bank.getOwner().toString());
                    stmt.setDouble(4, bank.getBalance());
                    stmt.setLong(5, bank.getCreatedAt());
                    stmt.executeUpdate();
                }
                try (PreparedStatement stmt = connection.prepareStatement(
                        "DELETE FROM dze_bank_members WHERE bank_key = ?")) {
                    stmt.setString(1, bank.getKey());
                    stmt.executeUpdate();
                }
                try (PreparedStatement stmt = connection.prepareStatement(
                        "INSERT INTO dze_bank_members (bank_key, member_uuid) VALUES (?, ?)")) {
                    for (UUID member : bank.getMembers()) {
                        stmt.setString(1, bank.getKey());
                        stmt.setString(2, member.toString());
                        stmt.addBatch();
                    }
                    stmt.executeBatch();
                }
                connection.commit();
                return true;
            } catch (SQLException e) {
                connection.rollback();
                throw e;
            } finally {
                connection.setAutoCommit(previousAutoCommit);
            }
        } catch (SQLException e) {
            plugin.getLogger().log(Level.SEVERE, "Failed to save bank " + bank.getName(), e);
            return false;
        }
    }

    @Override
    public boolean deleteBank(String bankKey) {
        if (bankKey == null || bankKey.isBlank()) return false;
        try (Connection connection = dataSource.getConnection();
             PreparedStatement stmt = connection.prepareStatement("DELETE FROM dze_banks WHERE bank_key = ?")) {
            stmt.setString(1, bankKey.toLowerCase(Locale.ROOT));
            stmt.executeUpdate();
            return true;
        } catch (SQLException e) {
            plugin.getLogger().log(Level.SEVERE, "Failed to delete bank " + bankKey, e);
            return false;
        }
    }

    @Override
    public void close() {
        if (dataSource != null && !dataSource.isClosed()) {
            dataSource.close();
        }
    }
}
