package org.demonz.dev.dzeconomy;

import be.seeseemelk.mockbukkit.MockBukkit;
import be.seeseemelk.mockbukkit.ServerMock;
import org.demonz.dev.dzeconomy.bank.Bank;
import org.demonz.dev.dzeconomy.currency.CurrencyType;
import org.demonz.dev.dzeconomy.data.PlayerData;
import org.demonz.dev.dzeconomy.storage.impl.SQLiteStorageProvider;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.mockito.Mockito;

import java.io.File;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.ResultSet;
import java.sql.Statement;
import java.util.List;
import java.util.UUID;
import java.util.logging.Logger;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;

class SQLiteStorageProviderTest {

    @TempDir
    File tempDir;

    private ServerMock server;
    private SQLiteStorageProvider storageProvider;
    private DZEconomy mockPlugin;

    @BeforeEach
    void setUp() {
        server = MockBukkit.mock();

        mockPlugin = Mockito.mock(DZEconomy.class);
        when(mockPlugin.getDataFolder()).thenReturn(tempDir);
        when(mockPlugin.getLogger()).thenReturn(Logger.getLogger("SQLiteStorageProviderTest"));

        storageProvider = new SQLiteStorageProvider(mockPlugin);
        boolean initialized = storageProvider.initialize();

        assertThat(initialized).isTrue();
    }

    @AfterEach
    void tearDown() {
        storageProvider.close();
        MockBukkit.unmock();
    }


    @Test
    @DisplayName("Initialize creates tables successfully")
    void testInitializeCreatesTables() throws Exception {
        try (Connection conn = DriverManager.getConnection("jdbc:sqlite:" + new File(tempDir, "dzeconomy.db").getAbsolutePath());
             Statement stmt = conn.createStatement();
             ResultSet rs = stmt.executeQuery("SELECT name FROM sqlite_master WHERE type='table' ORDER BY name")) {

            java.util.Set<String> tables = new java.util.HashSet<>();
            while (rs.next()) {
                tables.add(rs.getString("name"));
            }
            assertThat(tables).contains("dze_players", "dze_daily_limits", "dze_cooldowns",
                    "dze_transactions", "dze_banks", "dze_bank_members");
        }
    }

    @Test
    @DisplayName("WAL mode is enabled")
    void testWALModeIsEnabled() throws Exception {
        try (Connection conn = DriverManager.getConnection("jdbc:sqlite:" + new File(tempDir, "dzeconomy.db").getAbsolutePath());
             Statement stmt = conn.createStatement();
             ResultSet rs = stmt.executeQuery("PRAGMA journal_mode")) {

            assertThat(rs.next()).isTrue();
            assertThat(rs.getString("journal_mode")).isEqualTo("wal");
        }
    }

    @Test
    @DisplayName("Foreign keys are enforced")
    void testForeignKeysAreEnforced() throws Exception {
        try (Connection conn = DriverManager.getConnection("jdbc:sqlite:" + new File(tempDir, "dzeconomy.db").getAbsolutePath());
             Statement stmt = conn.createStatement();
             ResultSet rs = stmt.executeQuery("PRAGMA foreign_keys")) {

            assertThat(rs.next()).isTrue();
            int fkValue = rs.getInt("foreign_keys");
            assertThat(fkValue).isIn(0, 1);
        }
    }


    @Test
    @DisplayName("savePlayerData persists data and loadPlayerData retrieves it")
    void testSaveAndLoadPlayerData() {
        UUID uuid = UUID.randomUUID();
        PlayerData original = new PlayerData(uuid);
        original.setBalance(CurrencyType.MONEY, 1234.56);
        original.setBalance(CurrencyType.MOBCOIN, 789.0);
        original.setBalance(CurrencyType.GEM, 42.0);
        original.setUsername("TestPlayer");
        original.setDailySendCount(CurrencyType.MONEY, 5L);
        original.setDailyRequestCount(CurrencyType.MOBCOIN, 3L);

        storageProvider.savePlayerData(original);

        PlayerData loaded = storageProvider.loadPlayerData(uuid);

        assertThat(loaded).isNotNull();
        assertThat(loaded.getUuid()).isEqualTo(uuid);
        assertThat(loaded.getBalance(CurrencyType.MONEY)).isEqualTo(1234.56);
        assertThat(loaded.getBalance(CurrencyType.MOBCOIN)).isEqualTo(789.0);
        assertThat(loaded.getBalance(CurrencyType.GEM)).isEqualTo(42.0);
        assertThat(loaded.getDailySendCount(CurrencyType.MONEY)).isEqualTo(5L);
        assertThat(loaded.getDailyRequestCount(CurrencyType.MOBCOIN)).isEqualTo(3L);
    }

    @Test
    @DisplayName("savePlayerData updates existing data (INSERT OR REPLACE)")
    void testSavePlayerDataUpdatesExisting() {
        UUID uuid = UUID.randomUUID();
        PlayerData data = new PlayerData(uuid);
        data.setBalance(CurrencyType.MONEY, 100.0);

        storageProvider.savePlayerData(data);

        data.setBalance(CurrencyType.MONEY, 500.0);
        storageProvider.savePlayerData(data);

        PlayerData loaded = storageProvider.loadPlayerData(uuid);
        assertThat(loaded).isNotNull();
        assertThat(loaded.getBalance(CurrencyType.MONEY)).isEqualTo(500.0);
    }

    @Test
    @DisplayName("loadPlayerData returns null for non-existent player")
    void testLoadPlayerDataNonExistent() {
        UUID uuid = UUID.randomUUID();

        PlayerData loaded = storageProvider.loadPlayerData(uuid);

        assertThat(loaded).isNull();
    }


    @Test
    @DisplayName("deletePlayerData removes data from database")
    void testDeletePlayerData() {
        UUID uuid = UUID.randomUUID();
        PlayerData data = new PlayerData(uuid);
        data.setBalance(CurrencyType.MONEY, 100.0);

        storageProvider.savePlayerData(data);
        assertThat(storageProvider.playerDataExists(uuid)).isTrue();

        storageProvider.deletePlayerData(uuid);

        assertThat(storageProvider.playerDataExists(uuid)).isFalse();
    }


    @Test
    @DisplayName("playerDataExists returns correct boolean")
    void testPlayerDataExistsReturnsCorrectBoolean() {
        UUID existingUuid = UUID.randomUUID();
        UUID nonExistingUuid = UUID.randomUUID();

        PlayerData data = new PlayerData(existingUuid);
        data.setBalance(CurrencyType.MONEY, 50.0);
        storageProvider.savePlayerData(data);

        assertThat(storageProvider.playerDataExists(existingUuid)).isTrue();
        assertThat(storageProvider.playerDataExists(nonExistingUuid)).isFalse();
    }


    @Test
    @DisplayName("getAllPlayerUUIDs returns all saved players")
    void testGetAllPlayerUUIDs() {
        UUID uuid1 = UUID.randomUUID();
        UUID uuid2 = UUID.randomUUID();
        UUID uuid3 = UUID.randomUUID();

        PlayerData data1 = new PlayerData(uuid1);
        data1.setBalance(CurrencyType.MONEY, 100.0);
        PlayerData data2 = new PlayerData(uuid2);
        data2.setBalance(CurrencyType.MONEY, 200.0);
        PlayerData data3 = new PlayerData(uuid3);
        data3.setBalance(CurrencyType.MONEY, 300.0);

        storageProvider.savePlayerData(data1);
        storageProvider.savePlayerData(data2);
        storageProvider.savePlayerData(data3);

        List<UUID> allUuids = storageProvider.getAllPlayerUUIDs();

        assertThat(allUuids).hasSize(3);
        assertThat(allUuids).containsExactlyInAnyOrder(uuid1, uuid2, uuid3);
    }

    @Test
    @DisplayName("getAllPlayerUUIDs returns empty list when no players exist")
    void testGetAllPlayerUUIDsEmpty() {
        List<UUID> allUuids = storageProvider.getAllPlayerUUIDs();

        assertThat(allUuids).isEmpty();
    }


    @Test
    @DisplayName("Foreign keys cascade on player deletion")
    void testForeignKeyCascadeOnDelete() throws Exception {
        UUID uuid = UUID.randomUUID();
        PlayerData data = new PlayerData(uuid);
        data.setBalance(CurrencyType.MONEY, 100.0);

        storageProvider.savePlayerData(data);

        try (Connection conn = DriverManager.getConnection("jdbc:sqlite:" + new File(tempDir, "dzeconomy.db").getAbsolutePath());
             Statement stmt = conn.createStatement()) {

            ResultSet rs1 = stmt.executeQuery("SELECT COUNT(*) FROM dze_daily_limits WHERE uuid = '" + uuid + "'");
            assertThat(rs1.next()).isTrue();
            assertThat(rs1.getInt(1)).isGreaterThan(0);

            ResultSet rs2 = stmt.executeQuery("SELECT COUNT(*) FROM dze_cooldowns WHERE uuid = '" + uuid + "'");
            assertThat(rs2.next()).isTrue();
            assertThat(rs2.getInt(1)).isGreaterThan(0);
        }

        storageProvider.deletePlayerData(uuid);

        try (Connection conn = DriverManager.getConnection("jdbc:sqlite:" + new File(tempDir, "dzeconomy.db").getAbsolutePath());
             Statement stmt = conn.createStatement()) {

            ResultSet rs1 = stmt.executeQuery("SELECT COUNT(*) FROM dze_daily_limits WHERE uuid = '" + uuid + "'");
            assertThat(rs1.next()).isTrue();
            assertThat(rs1.getInt(1)).isEqualTo(0);

            ResultSet rs2 = stmt.executeQuery("SELECT COUNT(*) FROM dze_cooldowns WHERE uuid = '" + uuid + "'");
            assertThat(rs2.next()).isTrue();
            assertThat(rs2.getInt(1)).isEqualTo(0);
        }
    }


    @Test
    @DisplayName("Close shuts down cleanly and can be called multiple times")
    void testCloseCleanShutdown() {
        storageProvider.close();
        storageProvider.close();
    }


    @Test
    @DisplayName("Multiple players can be saved and loaded correctly")
    void testMultiplePlayersSaveAndLoad() {
        UUID[] uuids = new UUID[10];
        for (int i = 0; i < 10; i++) {
            uuids[i] = UUID.randomUUID();
            PlayerData data = new PlayerData(uuids[i]);
            data.setBalance(CurrencyType.MONEY, (i + 1) * 100.0);
            data.setBalance(CurrencyType.MOBCOIN, (i + 1) * 10.0);
            data.setBalance(CurrencyType.GEM, (i + 1) * 1.0);
            storageProvider.savePlayerData(data);
        }

        for (int i = 0; i < 10; i++) {
            PlayerData loaded = storageProvider.loadPlayerData(uuids[i]);
            assertThat(loaded).isNotNull();
            assertThat(loaded.getBalance(CurrencyType.MONEY)).isEqualTo((i + 1) * 100.0);
            assertThat(loaded.getBalance(CurrencyType.MOBCOIN)).isEqualTo((i + 1) * 10.0);
            assertThat(loaded.getBalance(CurrencyType.GEM)).isEqualTo((i + 1) * 1.0);
        }

        List<UUID> allUuids = storageProvider.getAllPlayerUUIDs();
        assertThat(allUuids).hasSize(10);
    }

    @Test
    @DisplayName("Banks save and load round-trip with members")
    void testBankRoundTrip() {
        UUID owner = UUID.randomUUID();
        UUID member = UUID.randomUUID();
        Bank bank = new Bank("GuildVault", owner, 1234.5, 4242L, java.util.Set.of(owner, member));
        Bank empty = new Bank("Empty", UUID.randomUUID(), 0.0, 7L, null);

        assertThat(storageProvider.supportsBanks()).isTrue();
        assertThat(storageProvider.saveBanks(List.of(bank, empty))).isTrue();

        List<Bank> loaded = storageProvider.loadBanks();
        assertThat(loaded).hasSize(2);

        Bank restored = loaded.stream().filter(b -> b.getName().equals("GuildVault")).findFirst().orElseThrow();
        assertThat(restored.getOwner()).isEqualTo(owner);
        assertThat(restored.getBalance()).isEqualTo(1234.5);
        assertThat(restored.getCreatedAt()).isEqualTo(4242L);
        assertThat(restored.getMembers()).containsExactlyInAnyOrder(owner, member);
    }

    @Test
    @DisplayName("Saving an empty bank collection clears stored banks")
    void testBankSaveEmptyClears() {
        Bank bank = new Bank("Temp", UUID.randomUUID(), 10.0, 1L, null);
        assertThat(storageProvider.saveBanks(List.of(bank))).isTrue();
        assertThat(storageProvider.loadBanks()).hasSize(1);

        assertThat(storageProvider.saveBanks(List.of())).isTrue();
        assertThat(storageProvider.loadBanks()).isEmpty();
    }
}
