package org.demonz.dev.dzeconomy;

import be.seeseemelk.mockbukkit.MockBukkit;
import be.seeseemelk.mockbukkit.ServerMock;
import be.seeseemelk.mockbukkit.entity.PlayerMock;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.entity.LivingEntity;
import org.demonz.dev.dzeconomy.bank.Bank;
import org.demonz.dev.dzeconomy.bank.BankManager;
import org.demonz.dev.dzeconomy.currency.CurrencyType;
import org.demonz.dev.dzeconomy.integration.VaultEconomyBridge;
import org.demonz.dev.dzeconomy.listener.EntityDeathListener;
import org.demonz.dev.dzeconomy.manager.MigrationManager;
import org.demonz.dev.dzeconomy.storage.StorageProvider;
import org.demonz.dev.dzeconomy.storage.impl.SQLiteStorageProvider;
import org.demonz.dev.dzeconomy.sync.RedisSyncManager;
import org.demonz.dev.dzeconomy.task.InterestTask;
import org.demonz.dev.dzeconomy.util.ColorUtil;
import org.demonz.dev.dzeconomy.util.MessagesUtil;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.DayOfWeek;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class RegressionSuiteTest {

    private ServerMock server;
    private DZEconomy plugin;

    @BeforeEach
    void setUp() {
        server = MockBukkit.mock();
        plugin = MockBukkit.load(DZEconomy.class);
    }

    @AfterEach
    void tearDown() {
        MockBukkit.unmock();
    }

    @Test
    @DisplayName("MessagesUtil maps all bank, transfer, and command placeholders")
    void messagesUtilPlaceholderMapping() {
        MessagesUtil util = new MessagesUtil(plugin);
        assertThat(util.getMessage("transfer-cancelled")).doesNotContain("Message not found");
        assertThat(util.getMessage("bank.not-found", "%bank%", "VaultA"))
                .contains("VaultA")
                .doesNotContain("{bank}");
        assertThat(util.getMessage("bank.info",
                "%bank%", "VaultA",
                "%owner%", "Alice",
                "%members%", "3",
                "%amount%", "100.00",
                "%symbol%", "$"))
                .contains("VaultA", "Alice", "3", "$100.00")
                .doesNotContain("{owner}")
                .doesNotContain("{members}");
        assertThat(util.getMessage("migrate-same-storage", "%backend%", "flatfile"))
                .contains("flatfile")
                .doesNotContain("{backend}");
        assertThat(util.getMessage("unknown-subcommand", "%command%", "economy", "%subcommand%", "bogus"))
                .contains("economy")
                .doesNotContain("{command}");
        assertThat(util.getMessage("invalid-page", "%input%", "abc"))
                .contains("abc")
                .doesNotContain("{input}");
    }

    @Test
    @DisplayName("BankManager deleteBankAndRefund atomically refunds and respects max balance")
    void bankDeleteAndRefundAndRounding() {
        plugin.getConfigManager().getConfig().set("banks.enabled", true);
        plugin.getConfigManager().getConfig().set("currencies.money.max-balance", 1000.0);
        UUID owner = UUID.randomUUID();
        plugin.getCurrencyManager().setBalance(owner, CurrencyType.MONEY, 500.0);

        BankManager banks = plugin.getBankManager();
        assertThat(banks.createBank("Town", owner)).isEqualTo(BankManager.Result.SUCCESS);
        assertThat(banks.deposit("Town", owner, 200.0)).isEqualTo(BankManager.Result.SUCCESS);
        assertThat(banks.deposit("Town", owner, 0.001)).isEqualTo(BankManager.Result.INVALID_AMOUNT);

        plugin.getCurrencyManager().setBalance(owner, CurrencyType.MONEY, 950.0);
        BankManager.DeleteResult blocked = banks.deleteBankAndRefund("Town", owner, false);
        assertThat(blocked.result()).isEqualTo(BankManager.Result.BALANCE_LIMIT);
        assertThat(banks.getBank("Town")).isNotNull();

        plugin.getCurrencyManager().setBalance(owner, CurrencyType.MONEY, 500.0);
        BankManager.DeleteResult refunded = banks.deleteBankAndRefund("Town", owner, false);
        assertThat(refunded.result()).isEqualTo(BankManager.Result.SUCCESS);
        assertThat(refunded.refundedBalance()).isEqualTo(200.0);
        assertThat(plugin.getCurrencyManager().getBalance(owner, CurrencyType.MONEY)).isEqualTo(700.0);
        assertThat(banks.getBank("Town")).isNull();
    }

    @Test
    @DisplayName("InterestTask records baseline timestamp before paying and clears on quit")
    void interestTaskBaselineAndCleanup() {
        FileConfiguration ranks = plugin.getConfigManager().getRanks();
        ranks.set("default.perks.interest.enabled", true);
        ranks.set("default.perks.interest.rate", 10.0);
        ranks.set("default.perks.interest.interval", 1);
        plugin.getRankManager().reloadRanks();

        PlayerMock player = server.addPlayer("Saver");
        UUID uuid = player.getUniqueId();
        plugin.getCurrencyManager().setBalance(uuid, CurrencyType.MONEY, 100.0);

        InterestTask task = new InterestTask(plugin);
        task.run();
        assertThat(plugin.getCurrencyManager().getBalance(uuid, CurrencyType.MONEY)).isEqualTo(100.0);

        task.removePlayer(uuid);
        task.run();
        assertThat(plugin.getCurrencyManager().getBalance(uuid, CurrencyType.MONEY)).isEqualTo(100.0);
    }

    @Test
    @DisplayName("EntityDeathListener implements streaks, aliases, and scheduled/custom events")
    void mobRewardsFeatures() {
        FileConfiguration mobCfg = plugin.getConfigManager().getMobRewards();
        mobCfg.set("global-multipliers.mobcoin", 2.0);
        mobCfg.set("kill-streaks.enabled", true);
        mobCfg.set("kill-streaks.window", 10);
        mobCfg.set("kill-streaks.tiers.2.multiplier", 1.5);
        mobCfg.set("kill-streaks.tiers.2.message", "Streak {kills} {multiplier}");
        mobCfg.set("events.enabled", true);
        mobCfg.set("events.weekend.enabled", true);
        mobCfg.set("events.weekend.days", List.of("SATURDAY"));
        mobCfg.set("events.weekend.multiplier", 2.0);
        mobCfg.set("events.night.enabled", true);
        mobCfg.set("events.night.start-tick", 13000);
        mobCfg.set("events.night.end-tick", 23000);
        mobCfg.set("events.night.multiplier", 3.0);
        mobCfg.set("events.custom-events.festival.multiplier", 4.0);
        mobCfg.set("events.custom-events.festival.currency", "mobcoin");
        mobCfg.set("events.custom-events.festival.message", "");
        mobCfg.set("custom.INFERNAL_ZOMBIE.mobcoin", 10);

        EntityDeathListener listener = plugin.getEntityDeathListener();
        listener.reload();

        assertThat(listener.lookupRewardKey("SNOWMAN", null)).isEqualTo("SNOW_GOLEM");
        assertThat(listener.lookupRewardKey("SNOW_GOLEM", null)).isEqualTo("SNOW_GOLEM");

        UUID killer = UUID.randomUUID();
        long t0 = 100_000L;
        EntityDeathListener.StreakResult first = listener.advanceKillStreak(killer, t0);
        assertThat(first.count()).isEqualTo(1);
        assertThat(first.multiplier()).isEqualTo(1.0);
        EntityDeathListener.StreakResult second = listener.advanceKillStreak(killer, t0 + 1000L);
        assertThat(second.count()).isEqualTo(2);
        assertThat(second.multiplier()).isEqualTo(1.5);
        assertThat(second.message()).contains("{kills}");

        listener.removePlayer(killer);
        EntityDeathListener.StreakResult afterQuit = listener.advanceKillStreak(killer, t0 + 2000L);
        assertThat(afterQuit.count()).isEqualTo(1);

        LocalDateTime saturday = LocalDateTime.of(2026, 12, 19, 12, 0);
        assertThat(saturday.getDayOfWeek()).isEqualTo(DayOfWeek.SATURDAY);
        assertThat(listener.evaluateEventMultiplier(CurrencyType.MONEY, 1000L, saturday)).isEqualTo(2.0);
        assertThat(listener.evaluateEventMultiplier(CurrencyType.MONEY, 15000L, saturday)).isEqualTo(3.0);

        assertThat(listener.startEvent("festival")).isTrue();
        assertThat(listener.evaluateEventMultiplier(CurrencyType.MOBCOIN, 1000L, saturday)).isEqualTo(4.0);
        assertThat(listener.evaluateEventMultiplier(CurrencyType.MONEY, 1000L, saturday)).isEqualTo(2.0);
        assertThat(listener.stopEvent("festival")).isTrue();

        LivingEntity customMob = org.mockito.Mockito.mock(LivingEntity.class);
        org.mockito.Mockito.when(customMob.getUniqueId()).thenReturn(UUID.randomUUID());
        org.mockito.Mockito.when(customMob.getCustomName()).thenReturn("\u00a7cInfernal Zombie");
        assertThat(listener.lookupRewardKey("ZOMBIE", customMob)).isEqualTo("INFERNAL_ZOMBIE");
    }

    @Test
    @DisplayName("RedisSyncManager validates RESP bulk-string CRLF terminator")
    void redisBulkStringTerminatorValidation() throws Exception {
        Method readReply = RedisSyncManager.class.getDeclaredMethod("readReply", InputStream.class);
        readReply.setAccessible(true);

        ByteArrayInputStream valid = new ByteArrayInputStream("$5\r\nhello\r\n".getBytes(StandardCharsets.UTF_8));
        assertThat(readReply.invoke(null, valid)).isEqualTo("hello");

        ByteArrayInputStream malformed = new ByteArrayInputStream("$5\r\nhello\nX".getBytes(StandardCharsets.UTF_8));
        assertThatThrownBy(() -> readReply.invoke(null, malformed))
                .isInstanceOf(InvocationTargetException.class)
                .hasCauseInstanceOf(IOException.class);
    }

    @Test
    @DisplayName("WebhookManager source uses clean Unicode bullet without mojibake")
    void webhookNoMojibake() throws IOException {
        Path path = Path.of("src/main/java/org/demonz/dev/dzeconomy/manager/WebhookManager.java");
        String content = Files.readString(path, StandardCharsets.UTF_8);
        assertThat(content).doesNotContain("â€¢");
        assertThat(content).contains("\\u2022");
    }

    @Test
    @DisplayName("ColorUtil strips legacy, bracket, and section-x hex codes when configured")
    void colorUtilStripsHexFormats() {
        plugin.getConfigManager().getConfig().set("bedrock.strip-hex", true);
        plugin.getConfigManager().getConfig().set("messages.minimessage", false);
        String stripped = ColorUtil.translate("&#ff0000<#00ff00>\u00a7x\u00a71\u00a72\u00a73\u00a74\u00a75\u00a76Hello");
        assertThat(stripped).isEqualTo("Hello");
    }

    @Test
    @DisplayName("MigrationManager normalizes yaml and flatfile storage names")
    void migrationNormalization() {
        assertThat(MigrationManager.normalizeStorageType("YAML")).isEqualTo("flatfile");
        assertThat(MigrationManager.normalizeStorageType("flatfile")).isEqualTo("flatfile");
        assertThat(MigrationManager.normalizeStorageType("SQLite")).isEqualTo("sqlite");
    }

    @Test
    @DisplayName("ConfigManager loads custom unbundled language overlay without losing messages.yml")
    void configManagerCustomLanguageOverlay() throws IOException {
        Path customLang = plugin.getDataFolder().toPath().resolve("messages_fr.yml");
        Files.writeString(customLang, "prefix: \"&b[FR] \"\n", StandardCharsets.UTF_8);
        plugin.getConfigManager().getConfig().set("language", "fr");
        plugin.getConfigManager().saveConfig();
        plugin.getConfigManager().reloadAll();

        assertThat(plugin.getConfigManager().getMessages().getString("prefix")).isEqualTo("&b[FR] ");
        assertThat(plugin.getConfigManager().getMessages().getString("balance.self")).isNotNull();
    }

    @Test
    @DisplayName("SQLiteStorageProvider supports incremental bank upsert, delete, and existence checks")
    void sqliteIncrementalBankAndExistence() {
        StorageProvider provider = new SQLiteStorageProvider(plugin);
        assertThat(provider.initialize()).isTrue();
        try {
            UUID unknown = UUID.randomUUID();
            assertThat(provider.checkPlayerDataExists(unknown)).isFalse();

            Bank bank = new Bank("Guild", unknown, 125.0, System.currentTimeMillis(), Set.of(unknown));
            assertThat(provider.saveBank(bank)).isTrue();
            assertThat(provider.loadBanks()).extracting(Bank::getName).contains("Guild");

            assertThat(provider.deleteBank(bank.getKey())).isTrue();
            assertThat(provider.loadBanks()).extracting(Bank::getName).doesNotContain("Guild");

            org.demonz.dev.dzeconomy.transaction.TransactionRecord rec =
                    org.demonz.dev.dzeconomy.transaction.TransactionRecord.create(
                            unknown, null, CurrencyType.MONEY,
                            org.demonz.dev.dzeconomy.transaction.TransactionType.PAYOUT,
                            10.0, 10.0, "dup-test");
            provider.logTransactions(List.of(rec));
            provider.logTransactions(List.of(rec));
            assertThat(provider.getTransactions(unknown, 10, 0)).hasSize(1);
        } finally {
            provider.close();
        }
    }

    @Test
    @DisplayName("MessagesUtil formats payouts.received with symbol without unreplaced placeholders")
    void payoutMessageReplacesSymbol() {
        MessagesUtil util = new MessagesUtil(plugin);
        String msg = util.getMessage("payouts.received",
                "%currency%", "money",
                "%symbol%", "$",
                "%amount%", "100.00");
        assertThat(msg).contains("$100.00").doesNotContain("{symbol}");
    }

    @Test
    @DisplayName("UpdateManager notifies console with colored message and Discord invite")
    void updateManagerColoredConsoleNotification() throws Exception {
        org.demonz.dev.dzeconomy.update.UpdateManager manager = plugin.getUpdateManager();
        java.lang.reflect.Field field = manager.getClass().getDeclaredField("latestCandidate");
        field.setAccessible(true);
        field.set(manager, new org.demonz.dev.dzeconomy.update.UpdateCandidate(
                "2.5.0", "demonz", "https://demonz.org/api/projects/download/dzeconomy", "release"));

        java.lang.reflect.Method notify = manager.getClass().getDeclaredMethod("notifyAdmins");
        notify.setAccessible(true);
        notify.invoke(manager);

        be.seeseemelk.mockbukkit.command.ConsoleCommandSenderMock console =
                (be.seeseemelk.mockbukkit.command.ConsoleCommandSenderMock) server.getConsoleSender();
        StringBuilder output = new StringBuilder();
        String line;
        while ((line = console.nextMessage()) != null) {
            output.append(line).append('\n');
        }
        String joined = output.toString();
        assertThat(joined).contains("2.5.0");
        assertThat(joined).contains("https://discord.gg/GYsTt96ypf");
        assertThat(joined).contains("\u00a7");
    }

    @Test
    @DisplayName("VaultEconomyBridge.has does not materialize unknown accounts")
    void vaultHasDoesNotCreateAccount() {
        VaultEconomyBridge bridge = new VaultEconomyBridge(plugin);
        UUID ghost = UUID.randomUUID();
        org.bukkit.OfflinePlayer offline = server.getOfflinePlayer(ghost);
        assertThat(bridge.has(offline, 10.0)).isFalse();
        assertThat(plugin.getCurrencyManager().getPlayerData(ghost)).isNull();
    }
}
