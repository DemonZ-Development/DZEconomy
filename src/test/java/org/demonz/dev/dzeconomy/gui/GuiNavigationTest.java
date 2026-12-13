package org.demonz.dev.dzeconomy.gui;

import be.seeseemelk.mockbukkit.MockBukkit;
import be.seeseemelk.mockbukkit.ServerMock;
import org.bukkit.OfflinePlayer;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.demonz.dev.dzeconomy.DZEconomy;
import org.demonz.dev.dzeconomy.bank.Bank;
import org.demonz.dev.dzeconomy.bank.BankManager;
import org.demonz.dev.dzeconomy.config.ConfigManager;
import org.demonz.dev.dzeconomy.currency.CurrencyManager;
import org.demonz.dev.dzeconomy.currency.CurrencyType;
import org.demonz.dev.dzeconomy.transaction.TransactionRecord;
import org.demonz.dev.dzeconomy.transaction.TransactionType;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;

import java.util.List;
import java.util.Set;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyDouble;
import static org.mockito.Mockito.when;

class GuiNavigationTest {

    private ServerMock server;
    private DZEconomy plugin;
    private Player player;

    @BeforeEach
    void setUp() {
        server = MockBukkit.mock();
        player = server.addPlayer("GuiPlayer");

        plugin = Mockito.mock(DZEconomy.class);

        CurrencyManager currencyManager = Mockito.mock(CurrencyManager.class);
        when(currencyManager.formatAmount(any(CurrencyType.class), anyDouble())).thenReturn("100");
        when(currencyManager.getBalance(Mockito.any(UUID.class), any(CurrencyType.class))).thenReturn(1000.0);
        when(plugin.getCurrencyManager()).thenReturn(currencyManager);

        ConfigManager configManager = Mockito.mock(ConfigManager.class);
        when(configManager.getConfig()).thenReturn(new YamlConfiguration());
        when(plugin.getConfigManager()).thenReturn(configManager);
    }

    @AfterEach
    void tearDown() {
        MockBukkit.unmock();
    }

    private TransactionRecord record(double amount) {
        return TransactionRecord.create(player.getUniqueId(), null, CurrencyType.MONEY,
                TransactionType.ADMIN_ADD, amount, 1000.0, "");
    }

    @Test
    @DisplayName("History GUI exposes prev/next/wallet actions on a middle page")
    void historyGuiMiddlePage() {
        HistoryGui gui = HistoryGui.create(plugin, player, 2, List.of(record(10), record(-5)), 3);

        assertThat(gui.getPage()).isEqualTo(2);
        assertThat(gui.getTotalPages()).isEqualTo(3);
        assertThat(gui.actionAt(45)).isEqualTo("prev");
        assertThat(gui.actionAt(53)).isEqualTo("next");
        assertThat(gui.actionAt(47)).isEqualTo("wallet");
        assertThat(gui.actionAt(49)).isEqualTo("close");
        assertThat(gui.getInventory().getItem(0)).isNotNull();
        assertThat(gui.getInventory().getItem(1)).isNotNull();
    }

    @Test
    @DisplayName("History GUI hides pagination on a single page")
    void historyGuiSinglePage() {
        HistoryGui gui = HistoryGui.create(plugin, player, 1, List.of(record(10)), 1);

        assertThat(gui.actionAt(45)).isNull();
        assertThat(gui.actionAt(53)).isNull();
        assertThat(gui.actionAt(49)).isEqualTo("close");
    }

    @Test
    @DisplayName("Bank list GUI routes bank tiles and wallet back")
    void bankListGuiRoutes() {
        Bank bank = new Bank("Vault", player.getUniqueId(), 250.0, 1000L, Set.of(player.getUniqueId()));
        BankManager bankManager = Mockito.mock(BankManager.class);
        when(bankManager.getBanks()).thenReturn(List.of(bank));
        when(bankManager.getCurrency()).thenReturn(CurrencyType.MONEY);
        when(plugin.getBankManager()).thenReturn(bankManager);

        BankListGui gui = BankListGui.create(plugin, player, 1);

        assertThat(gui.actionAt(0)).isEqualTo("bank:vault");
        assertThat(gui.actionAt(47)).isEqualTo("wallet");
        assertThat(gui.actionAt(49)).isEqualTo("close");
    }

    @Test
    @DisplayName("Bank detail GUI exposes deposit, withdraw and back actions")
    void bankGuiActions() {
        Bank bank = new Bank("Vault", player.getUniqueId(), 250.0, 1000L, Set.of(player.getUniqueId()));
        BankManager bankManager = Mockito.mock(BankManager.class);
        when(bankManager.getCurrency()).thenReturn(CurrencyType.MONEY);
        when(plugin.getBankManager()).thenReturn(bankManager);

        BankGui gui = BankGui.create(plugin, player, bank, 2);

        assertThat(gui.actionAt(13)).isEqualTo("deposit");
        assertThat(gui.actionAt(15)).isEqualTo("withdraw");
        assertThat(gui.actionAt(21)).isEqualTo("back");
        assertThat(gui.getReturnPage()).isEqualTo(2);
        assertThat(gui.getBank().getName()).isEqualTo("Vault");
    }

    @Test
    @DisplayName("Transfer confirmation GUI carries transfer fields and actions")
    void transferConfirmGuiFields() {
        OfflinePlayer target = server.addPlayer("TargetPlayer");

        TransferConfirmGui gui = TransferConfirmGui.create(plugin, player, target, "TargetPlayer", 5000.0, CurrencyType.GEM);

        assertThat(gui.getSenderUuid()).isEqualTo(player.getUniqueId());
        assertThat(gui.getTargetUuid()).isEqualTo(target.getUniqueId());
        assertThat(gui.getTargetName()).isEqualTo("TargetPlayer");
        assertThat(gui.getAmount()).isEqualTo(5000.0);
        assertThat(gui.getCurrencyType()).isEqualTo(CurrencyType.GEM);
        assertThat(gui.actionAt(11)).isEqualTo("confirm");
        assertThat(gui.actionAt(15)).isEqualTo("cancel");
    }
}
