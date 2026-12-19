package org.demonz.dev.dzeconomy;

import be.seeseemelk.mockbukkit.MockBukkit;
import be.seeseemelk.mockbukkit.ServerMock;
import org.demonz.dev.dzeconomy.currency.CurrencyManager;
import org.demonz.dev.dzeconomy.currency.CurrencyType;
import org.demonz.dev.dzeconomy.data.CurrencyRequest;
import org.demonz.dev.dzeconomy.data.PlayerData;
import org.demonz.dev.dzeconomy.manager.RankManager;
import org.demonz.dev.dzeconomy.storage.StorageProvider;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;

import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.logging.Logger;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyDouble;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.when;

class CurrencyManagerTest {

    private ServerMock server;
    private DZEconomy mockPlugin;
    private StorageProvider mockStorage;
    private RankManager mockRankManager;
    private CurrencyManager currencyManager;
    private FileConfiguration testConfig;

    @BeforeEach
    void setUp() {
        server = MockBukkit.mock();

        mockPlugin = Mockito.mock(DZEconomy.class);
        mockStorage = Mockito.mock(StorageProvider.class);
        mockRankManager = Mockito.mock(RankManager.class);

        when(mockPlugin.getStorageProvider()).thenReturn(mockStorage);
        when(mockPlugin.getRankManager()).thenReturn(mockRankManager);
        when(mockPlugin.getLogger()).thenReturn(Logger.getLogger("CurrencyManagerTest"));

        when(mockStorage.loadPlayerData(any(UUID.class))).thenReturn(null);

        when(mockRankManager.getTransferTaxRate(any(UUID.class), any(CurrencyType.class))).thenReturn(0.0);

        testConfig = new YamlConfiguration();
        org.demonz.dev.dzeconomy.config.ConfigManager mockConfigManager =
                Mockito.mock(org.demonz.dev.dzeconomy.config.ConfigManager.class);
        when(mockPlugin.getConfigManager()).thenReturn(mockConfigManager);
        when(mockConfigManager.getConfig()).thenReturn(testConfig);

        currencyManager = new CurrencyManager(mockPlugin);
    }

    @AfterEach
    void tearDown() {
        MockBukkit.unmock();
    }


    @Test
    @DisplayName("addBalance increases balance correctly")
    void testAddBalanceWorks() {
        UUID uuid = UUID.randomUUID();

        boolean result = currencyManager.addBalance(uuid, CurrencyType.MONEY, 100.0);

        assertThat(result).isTrue();
        assertThat(currencyManager.getBalance(uuid, CurrencyType.MONEY)).isEqualTo(100.0);
    }

    @Test
    @DisplayName("addBalance with negative amount returns false")
    void testAddBalanceNegativeAmountFails() {
        UUID uuid = UUID.randomUUID();

        boolean result = currencyManager.addBalance(uuid, CurrencyType.MONEY, -50.0);

        assertThat(result).isFalse();
    }

    @Test
    @DisplayName("addBalance accumulates across multiple calls")
    void testAddBalanceAccumulates() {
        UUID uuid = UUID.randomUUID();

        currencyManager.addBalance(uuid, CurrencyType.MONEY, 100.0);
        currencyManager.addBalance(uuid, CurrencyType.MONEY, 200.0);

        assertThat(currencyManager.getBalance(uuid, CurrencyType.MONEY)).isEqualTo(300.0);
    }

    @Test
    @DisplayName("removeBalance decreases balance correctly")
    void testRemoveBalanceWorks() {
        UUID uuid = UUID.randomUUID();
        currencyManager.addBalance(uuid, CurrencyType.MONEY, 200.0);

        boolean result = currencyManager.removeBalance(uuid, CurrencyType.MONEY, 50.0);

        assertThat(result).isTrue();
        assertThat(currencyManager.getBalance(uuid, CurrencyType.MONEY)).isEqualTo(150.0);
    }

    @Test
    @DisplayName("removeBalance with insufficient funds returns false")
    void testRemoveBalanceInsufficientFunds() {
        UUID uuid = UUID.randomUUID();
        currencyManager.addBalance(uuid, CurrencyType.MONEY, 50.0);

        boolean result = currencyManager.removeBalance(uuid, CurrencyType.MONEY, 100.0);

        assertThat(result).isFalse();
        assertThat(currencyManager.getBalance(uuid, CurrencyType.MONEY)).isEqualTo(50.0);
    }

    @Test
    @DisplayName("removeBalance with negative amount returns false")
    void testRemoveBalanceNegativeAmountFails() {
        UUID uuid = UUID.randomUUID();

        boolean result = currencyManager.removeBalance(uuid, CurrencyType.MONEY, -10.0);

        assertThat(result).isFalse();
    }

    @Test
    @DisplayName("setBalance sets balance correctly")
    void testSetBalanceWorks() {
        UUID uuid = UUID.randomUUID();

        boolean result = currencyManager.setBalance(uuid, CurrencyType.MONEY, 500.0);

        assertThat(result).isTrue();
        assertThat(currencyManager.getBalance(uuid, CurrencyType.MONEY)).isEqualTo(500.0);
    }

    @Test
    @DisplayName("setBalance with negative amount returns false")
    void testSetBalanceNegativeFails() {
        UUID uuid = UUID.randomUUID();

        boolean result = currencyManager.setBalance(uuid, CurrencyType.MONEY, -10.0);

        assertThat(result).isFalse();
    }

    @Test
    @DisplayName("setBalance overwrites previous balance")
    void testSetBalanceOverwrites() {
        UUID uuid = UUID.randomUUID();
        currencyManager.addBalance(uuid, CurrencyType.MONEY, 100.0);

        currencyManager.setBalance(uuid, CurrencyType.MONEY, 999.0);

        assertThat(currencyManager.getBalance(uuid, CurrencyType.MONEY)).isEqualTo(999.0);
    }


    @Test
    @DisplayName("Transfer between players succeeds atomically")
    void testTransferBetweenPlayers() {
        UUID from = UUID.randomUUID();
        UUID to = UUID.randomUUID();
        currencyManager.setBalance(from, CurrencyType.MONEY, 1000.0);
        currencyManager.setBalance(to, CurrencyType.MONEY, 0.0);

        boolean result = currencyManager.transfer(from, to, CurrencyType.MONEY, 100.0);

        assertThat(result).isTrue();
        assertThat(currencyManager.getBalance(from, CurrencyType.MONEY)).isEqualTo(900.0);
        assertThat(currencyManager.getBalance(to, CurrencyType.MONEY)).isEqualTo(100.0);
    }

    @Test
    @DisplayName("Transfer applies tax rate from RankManager")
    void testTransferAppliesTaxRate() {
        UUID from = UUID.randomUUID();
        UUID to = UUID.randomUUID();
        currencyManager.setBalance(from, CurrencyType.MONEY, 1000.0);
        currencyManager.setBalance(to, CurrencyType.MONEY, 0.0);

        when(mockRankManager.getTransferTaxRate(any(UUID.class), any(CurrencyType.class))).thenReturn(0.10);

        boolean result = currencyManager.transfer(from, to, CurrencyType.MONEY, 100.0);

        assertThat(result).isTrue();
        assertThat(currencyManager.getBalance(from, CurrencyType.MONEY)).isEqualTo(900.0);
        assertThat(currencyManager.getBalance(to, CurrencyType.MONEY)).isCloseTo(90.0, within(0.001));
    }

    @Test
    @DisplayName("Transfer fails with insufficient funds")
    void testTransferFailsInsufficientFunds() {
        UUID from = UUID.randomUUID();
        UUID to = UUID.randomUUID();
        currencyManager.setBalance(from, CurrencyType.MONEY, 50.0);
        currencyManager.setBalance(to, CurrencyType.MONEY, 0.0);

        boolean result = currencyManager.transfer(from, to, CurrencyType.MONEY, 100.0);

        assertThat(result).isFalse();
        assertThat(currencyManager.getBalance(from, CurrencyType.MONEY)).isEqualTo(50.0);
        assertThat(currencyManager.getBalance(to, CurrencyType.MONEY)).isEqualTo(0.0);
    }

    @Test
    @DisplayName("Transfer fails for self-transfer")
    void testTransferFailsSelfTransfer() {
        UUID uuid = UUID.randomUUID();
        currencyManager.setBalance(uuid, CurrencyType.MONEY, 1000.0);

        boolean result = currencyManager.transfer(uuid, uuid, CurrencyType.MONEY, 100.0);

        assertThat(result).isFalse();
        assertThat(currencyManager.getBalance(uuid, CurrencyType.MONEY)).isEqualTo(1000.0);
    }

    @Test
    @DisplayName("Transfer fails with zero or negative amount")
    void testTransferFailsZeroOrNegativeAmount() {
        UUID from = UUID.randomUUID();
        UUID to = UUID.randomUUID();
        currencyManager.setBalance(from, CurrencyType.MONEY, 1000.0);

        assertThat(currencyManager.transfer(from, to, CurrencyType.MONEY, 0.0)).isFalse();
        assertThat(currencyManager.transfer(from, to, CurrencyType.MONEY, -10.0)).isFalse();
    }

    @Test
    @DisplayName("Concurrent transfers don't cause race conditions")
    void testConcurrentTransfersNoRaceCondition() throws Exception {
        UUID from = UUID.randomUUID();
        UUID to = UUID.randomUUID();
        currencyManager.setBalance(from, CurrencyType.MONEY, 10000.0);

        int threadCount = 50;
        double transferAmount = 10.0;
        ExecutorService executor = Executors.newFixedThreadPool(threadCount);
        AtomicInteger successCount = new AtomicInteger(0);
        CountDownLatch startGate = new CountDownLatch(1);
        CountDownLatch finishGate = new CountDownLatch(threadCount);

        for (int i = 0; i < threadCount; i++) {
            executor.submit(() -> {
                try {
                    startGate.await();
                    boolean result = currencyManager.transfer(from, to, CurrencyType.MONEY, transferAmount);
                    if (result) successCount.incrementAndGet();
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                } finally {
                    finishGate.countDown();
                }
            });
        }

        startGate.countDown();
        boolean completed = finishGate.await(10, TimeUnit.SECONDS);
        executor.shutdown();

        assertThat(completed).isTrue();

        double fromFinal = currencyManager.getBalance(from, CurrencyType.MONEY);
        double toFinal = currencyManager.getBalance(to, CurrencyType.MONEY);
        double totalTransferred = successCount.get() * transferAmount;

        assertThat(fromFinal).isEqualTo(10000.0 - totalTransferred);
        assertThat(toFinal).isCloseTo(totalTransferred, within(0.01));

        assertThat(fromFinal + toFinal).isCloseTo(10000.0, within(0.01));
    }


    @Test
    @DisplayName("Convert between currencies applies conversion rate")
    void testConvertBetweenCurrencies() {
        UUID uuid = UUID.randomUUID();
        currencyManager.setBalance(uuid, CurrencyType.MONEY, 1000.0);

        testConfig.set("conversion.rates.money-to-mobcoin", 10.0);
        testConfig.set("conversion.fee-percent", 0.0);

        boolean result = currencyManager.convert(uuid, CurrencyType.MONEY, CurrencyType.MOBCOIN, 100.0);

        assertThat(result).isTrue();
        assertThat(currencyManager.getBalance(uuid, CurrencyType.MONEY)).isEqualTo(900.0);
        assertThat(currencyManager.getBalance(uuid, CurrencyType.MOBCOIN)).isEqualTo(1000.0);
    }

    @Test
    @DisplayName("Convert fails for same currency type")
    void testConvertSameCurrencyFails() {
        UUID uuid = UUID.randomUUID();
        currencyManager.setBalance(uuid, CurrencyType.MONEY, 1000.0);

        boolean result = currencyManager.convert(uuid, CurrencyType.MONEY, CurrencyType.MONEY, 100.0);

        assertThat(result).isFalse();
    }

    @Test
    @DisplayName("Convert fails with zero or negative amount")
    void testConvertZeroOrNegativeFails() {
        UUID uuid = UUID.randomUUID();
        currencyManager.setBalance(uuid, CurrencyType.MONEY, 1000.0);

        assertThat(currencyManager.convert(uuid, CurrencyType.MONEY, CurrencyType.MOBCOIN, 0.0)).isFalse();
        assertThat(currencyManager.convert(uuid, CurrencyType.MONEY, CurrencyType.MOBCOIN, -5.0)).isFalse();
    }

    @Test
    @DisplayName("Convert uses default rate of 1.0 when not configured")
    void testConvertDefaultRate() {
        UUID uuid = UUID.randomUUID();
        currencyManager.setBalance(uuid, CurrencyType.MONEY, 500.0);

        boolean result = currencyManager.convert(uuid, CurrencyType.MONEY, CurrencyType.GEM, 100.0);

        assertThat(result).isTrue();
        assertThat(currencyManager.getBalance(uuid, CurrencyType.MONEY)).isEqualTo(400.0);
        assertThat(currencyManager.getBalance(uuid, CurrencyType.GEM)).isEqualTo(100.0);
    }


    @Test
    @DisplayName("getBalanceTop returns players sorted by balance descending")
    void testGetBalanceTopReturnsSortedResults() {
        UUID player1 = UUID.randomUUID();
        UUID player2 = UUID.randomUUID();
        UUID player3 = UUID.randomUUID();

        currencyManager.setBalance(player1, CurrencyType.MONEY, 300.0);
        currencyManager.setBalance(player2, CurrencyType.MONEY, 100.0);
        currencyManager.setBalance(player3, CurrencyType.MONEY, 500.0);

        when(mockStorage.getTopBalances(CurrencyType.MONEY.getId(), 3)).thenReturn(java.util.Arrays.asList(
                new java.util.AbstractMap.SimpleEntry<>(player3, 500.0),
                new java.util.AbstractMap.SimpleEntry<>(player1, 300.0),
                new java.util.AbstractMap.SimpleEntry<>(player2, 100.0)
        ));

        List<Map.Entry<UUID, Double>> top = currencyManager.getBalanceTopAsync(CurrencyType.MONEY, 3).join();

        assertThat(top).hasSize(3);
        assertThat(top.get(0).getKey()).isEqualTo(player3);
        assertThat(top.get(0).getValue()).isEqualTo(500.0);
        assertThat(top.get(1).getKey()).isEqualTo(player1);
        assertThat(top.get(1).getValue()).isEqualTo(300.0);
        assertThat(top.get(2).getKey()).isEqualTo(player2);
        assertThat(top.get(2).getValue()).isEqualTo(100.0);
    }

    @Test
    @DisplayName("getBalanceTop respects limit parameter")
    void testGetBalanceTopRespectsLimit() {
        UUID player1 = UUID.randomUUID();
        UUID player2 = UUID.randomUUID();
        UUID player3 = UUID.randomUUID();

        currencyManager.setBalance(player1, CurrencyType.MONEY, 300.0);
        currencyManager.setBalance(player2, CurrencyType.MONEY, 100.0);
        currencyManager.setBalance(player3, CurrencyType.MONEY, 500.0);

        when(mockStorage.getTopBalances(CurrencyType.MONEY.getId(), 2)).thenReturn(java.util.Arrays.asList(
                new java.util.AbstractMap.SimpleEntry<>(player3, 500.0),
                new java.util.AbstractMap.SimpleEntry<>(player1, 300.0)
        ));

        List<Map.Entry<UUID, Double>> top = currencyManager.getBalanceTopAsync(CurrencyType.MONEY, 2).join();

        assertThat(top).hasSize(2);
        assertThat(top.get(0).getValue()).isEqualTo(500.0);
        assertThat(top.get(1).getValue()).isEqualTo(300.0);
    }

    @Test
    @DisplayName("getBalanceTop returns empty list for no players")
    void testGetBalanceTopEmptyWhenNoPlayers() {
        when(mockStorage.getTopBalances(CurrencyType.MONEY.getId(), 10)).thenReturn(Collections.emptyList());
        List<Map.Entry<UUID, Double>> top = currencyManager.getBalanceTopAsync(CurrencyType.MONEY, 10).join();

        assertThat(top).isEmpty();
    }


    @Test
    @DisplayName("addRequest and removeRequest work correctly")
    void testAddAndRemoveRequest() {
        UUID requester = UUID.randomUUID();
        UUID requested = UUID.randomUUID();
        CurrencyRequest request = new CurrencyRequest(requester, requested, CurrencyType.MONEY, 100.0, 60000L);

        currencyManager.addRequest(request);

        assertThat(currencyManager.getRequestsForPlayer(requested)).hasSize(1);

        boolean removed = currencyManager.removeRequest(requested, request);
        assertThat(removed).isTrue();
        assertThat(currencyManager.getRequestsForPlayer(requested)).isEmpty();
    }

    @Test
    @DisplayName("removeRequest returns false for non-existent request")
    void testRemoveRequestNonExistent() {
        UUID requester = UUID.randomUUID();
        UUID requested = UUID.randomUUID();
        CurrencyRequest request = new CurrencyRequest(requester, requested, CurrencyType.MONEY, 100.0, 60000L);

        boolean removed = currencyManager.removeRequest(requested, request);
        assertThat(removed).isFalse();
    }

    @Test
    @DisplayName("findRequest returns matching request")
    void testFindRequest() {
        UUID requester = UUID.randomUUID();
        UUID requested = UUID.randomUUID();
        CurrencyRequest request = new CurrencyRequest(requester, requested, CurrencyType.MONEY, 100.0, 60000L);

        currencyManager.addRequest(request);

        CurrencyRequest found = currencyManager.findRequest(requester, requested, CurrencyType.MONEY);

        assertThat(found).isNotNull();
        assertThat(found.getRequesterUUID()).isEqualTo(requester);
        assertThat(found.getRequestedPlayerUUID()).isEqualTo(requested);
        assertThat(found.getCurrencyType()).isEqualTo(CurrencyType.MONEY);
        assertThat(found.getAmount()).isEqualTo(100.0);
    }

    @Test
    @DisplayName("findRequest returns null when no match")
    void testFindRequestNoMatch() {
        UUID requester = UUID.randomUUID();
        UUID requested = UUID.randomUUID();

        CurrencyRequest found = currencyManager.findRequest(requester, requested, CurrencyType.MONEY);

        assertThat(found).isNull();
    }

    @Test
    @DisplayName("findRequest differentiates by currency type")
    void testFindRequestDifferentCurrencyType() {
        UUID requester = UUID.randomUUID();
        UUID requested = UUID.randomUUID();
        CurrencyRequest moneyRequest = new CurrencyRequest(requester, requested, CurrencyType.MONEY, 100.0, 60000L);

        currencyManager.addRequest(moneyRequest);

        CurrencyRequest found = currencyManager.findRequest(requester, requested, CurrencyType.GEM);
        assertThat(found).isNull();
    }


    @Test
    @DisplayName("Failed load for an existing player does not mark them new")
    void testLoadFailureDoesNotMarkNewPlayer() {
        UUID uuid = UUID.randomUUID();
        when(mockStorage.loadPlayerData(uuid)).thenReturn(null);
        when(mockStorage.checkPlayerDataExists(uuid)).thenReturn(true);

        PlayerData data = currencyManager.loadPlayerData(uuid);

        assertThat(data).isNotNull();
        assertThat(data.isNewPlayer()).isFalse();
    }

    @Test
    @DisplayName("Storage error during existence check returns null instead of creating new player")
    void testLoadFailureWithStorageErrorReturnsNull() {
        UUID uuid = UUID.randomUUID();
        when(mockStorage.loadPlayerData(uuid)).thenReturn(null);
        when(mockStorage.checkPlayerDataExists(uuid)).thenReturn(null);

        PlayerData data = currencyManager.loadPlayerData(uuid);

        assertThat(data).isNull();
    }

    @Test
    @DisplayName("Missing record still marks a genuinely new player")
    void testMissingRecordMarksNewPlayer() {
        UUID uuid = UUID.randomUUID();
        when(mockStorage.loadPlayerData(uuid)).thenReturn(null);
        when(mockStorage.checkPlayerDataExists(uuid)).thenReturn(false);

        PlayerData data = currencyManager.loadPlayerData(uuid);

        assertThat(data).isNotNull();
        assertThat(data.isNewPlayer()).isTrue();
    }


    @Test
    @DisplayName("addBalance caps at the configured max-balance")
    void testAddBalanceRespectsMaxBalance() {
        UUID uuid = UUID.randomUUID();
        testConfig.set("currencies.money.max-balance", 150.0);

        currencyManager.addBalance(uuid, CurrencyType.MONEY, 100.0);
        currencyManager.addBalance(uuid, CurrencyType.MONEY, 100.0);

        assertThat(currencyManager.getBalance(uuid, CurrencyType.MONEY)).isEqualTo(150.0);
    }

    @Test
    @DisplayName("addBalance is unlimited when max-balance is -1")
    void testAddBalanceUnlimitedByDefault() {
        UUID uuid = UUID.randomUUID();

        currencyManager.addBalance(uuid, CurrencyType.MONEY, 1_000_000.0);

        assertThat(currencyManager.getBalance(uuid, CurrencyType.MONEY)).isEqualTo(1_000_000.0);
    }


    @Test
    @DisplayName("peekBalance returns null without creating a record")
    void testPeekBalanceNoRecordNoCreate() {
        UUID uuid = UUID.randomUUID();
        when(mockStorage.playerDataExists(uuid)).thenReturn(false);

        assertThat(currencyManager.peekBalance(uuid, CurrencyType.MONEY)).isNull();
        assertThat(currencyManager.getCachedBalance(uuid, CurrencyType.MONEY)).isNull();
    }

    @Test
    @DisplayName("getCachedBalance serves cached data without storage")
    void testCachedBalanceRead() {
        UUID uuid = UUID.randomUUID();
        currencyManager.addBalance(uuid, CurrencyType.MONEY, 42.0);

        assertThat(currencyManager.getCachedBalance(uuid, CurrencyType.MONEY)).isEqualTo(42.0);
        assertThat(currencyManager.getCachedBalance(UUID.randomUUID(), CurrencyType.MONEY)).isNull();
    }


    @Test
    @DisplayName("Balances are independent per currency type")
    void testBalancesIndependentPerCurrency() {
        UUID uuid = UUID.randomUUID();

        currencyManager.addBalance(uuid, CurrencyType.MONEY, 100.0);
        currencyManager.addBalance(uuid, CurrencyType.MOBCOIN, 50.0);
        currencyManager.addBalance(uuid, CurrencyType.GEM, 25.0);

        assertThat(currencyManager.getBalance(uuid, CurrencyType.MONEY)).isEqualTo(100.0);
        assertThat(currencyManager.getBalance(uuid, CurrencyType.MOBCOIN)).isEqualTo(50.0);
        assertThat(currencyManager.getBalance(uuid, CurrencyType.GEM)).isEqualTo(25.0);

        currencyManager.removeBalance(uuid, CurrencyType.MONEY, 30.0);
        assertThat(currencyManager.getBalance(uuid, CurrencyType.MONEY)).isEqualTo(70.0);
        assertThat(currencyManager.getBalance(uuid, CurrencyType.MOBCOIN)).isEqualTo(50.0);
        assertThat(currencyManager.getBalance(uuid, CurrencyType.GEM)).isEqualTo(25.0);
    }
}
