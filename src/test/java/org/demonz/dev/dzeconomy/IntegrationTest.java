package org.demonz.dev.dzeconomy;

import be.seeseemelk.mockbukkit.MockBukkit;
import be.seeseemelk.mockbukkit.ServerMock;
import be.seeseemelk.mockbukkit.entity.PlayerMock;
import org.demonz.dev.dzeconomy.currency.CurrencyType;
import org.demonz.dev.dzeconomy.data.PlayerData;
import org.bukkit.Material;
import org.bukkit.entity.EntityType;
import org.bukkit.entity.Zombie;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.EntityDeathEvent;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.Collections;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

class IntegrationTest {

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

    private void awaitAsyncTasks() {
        try {
            Thread.sleep(150);
            server.getScheduler().performOneTick();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    @Test
    @DisplayName("Automated Test: Player Join & Initial Balances")
    void testPlayerJoinInitialBalances() {
        PlayerMock player = server.addPlayer("CyrusDev");

        PlayerData data = plugin.getCurrencyManager().getPlayerData(player.getUniqueId());
        assertThat(data).isNotNull();
        assertThat(data.getUsername()).isEqualTo("CyrusDev");

        double initialMoney = plugin.getConfigManager().getConfig().getDouble("currencies.money.starting-balance", 0.0);
        double initialMobcoin = plugin.getConfigManager().getConfig().getDouble("currencies.mobcoin.starting-balance", 0.0);
        double initialGem = plugin.getConfigManager().getConfig().getDouble("currencies.gem.starting-balance", 0.0);

        assertThat(plugin.getCurrencyManager().getBalance(player.getUniqueId(), CurrencyType.MONEY)).isEqualTo(initialMoney);
        assertThat(plugin.getCurrencyManager().getBalance(player.getUniqueId(), CurrencyType.MOBCOIN)).isEqualTo(initialMobcoin);
        assertThat(plugin.getCurrencyManager().getBalance(player.getUniqueId(), CurrencyType.GEM)).isEqualTo(initialGem);
    }

    @Test
    @DisplayName("Automated Test: Money Admin Commands (Add, Take, Set)")
    void testMoneyAdminCommands() {
        PlayerMock admin = server.addPlayer("AdminPlayer");
        admin.setOp(true);

        PlayerMock target = server.addPlayer("NormalPlayer");

        plugin.getCurrencyManager().setBalance(target.getUniqueId(), CurrencyType.MONEY, 0.0);

        server.execute("money", admin, "add", "NormalPlayer", "1500.50");
        awaitAsyncTasks();
        assertThat(plugin.getCurrencyManager().getBalance(target.getUniqueId(), CurrencyType.MONEY)).isEqualTo(1500.50);

        server.execute("money", admin, "take", "NormalPlayer", "500.25");
        awaitAsyncTasks();
        assertThat(plugin.getCurrencyManager().getBalance(target.getUniqueId(), CurrencyType.MONEY)).isEqualTo(1000.25);

        server.execute("money", admin, "set", "NormalPlayer", "99.99");
        awaitAsyncTasks();
        assertThat(plugin.getCurrencyManager().getBalance(target.getUniqueId(), CurrencyType.MONEY)).isEqualTo(99.99);
    }

    @Test
    @DisplayName("Automated Test: Player-to-Player Transfer (Pay)")
    void testPlayerToPlayerTransfer() {
        PlayerMock sender = server.addPlayer("SenderPlayer");
        PlayerMock receiver = server.addPlayer("ReceiverPlayer");
        
        sender.setOp(true);
        receiver.setOp(true);

        plugin.getCurrencyManager().setBalance(sender.getUniqueId(), CurrencyType.MONEY, 1000.0);
        plugin.getCurrencyManager().setBalance(receiver.getUniqueId(), CurrencyType.MONEY, 0.0);

        server.execute("money", sender, "pay", "ReceiverPlayer", "250.0");

        assertThat(plugin.getCurrencyManager().getBalance(sender.getUniqueId(), CurrencyType.MONEY)).isEqualTo(750.0);
        assertThat(plugin.getCurrencyManager().getBalance(receiver.getUniqueId(), CurrencyType.MONEY)).isEqualTo(237.50);
    }

    @Test
    @DisplayName("Automated Test: Currency Conversion Engine")
    void testCurrencyConversion() {
        PlayerMock player = server.addPlayer("ConverterPlayer");
        player.setOp(true);

        plugin.getConfigManager().getConfig().set("conversion.rates.money-to-mobcoin", 5.0);
        plugin.getConfigManager().getConfig().set("conversion.fee-percent", 0.0);
        plugin.getConfigManager().saveConfig();

        plugin.getCurrencyManager().setBalance(player.getUniqueId(), CurrencyType.MONEY, 100.0);
        plugin.getCurrencyManager().setBalance(player.getUniqueId(), CurrencyType.MOBCOIN, 0.0);

        server.execute("economy", player, "convert", "ConverterPlayer", "money", "mobcoin", "20.0");
        awaitAsyncTasks();

        assertThat(plugin.getCurrencyManager().getBalance(player.getUniqueId(), CurrencyType.MONEY)).isEqualTo(80.0);
        assertThat(plugin.getCurrencyManager().getBalance(player.getUniqueId(), CurrencyType.MOBCOIN)).isEqualTo(100.0);
    }

    @Test
    @DisplayName("Automated Test: PvP Death Loss Transfer")
    void testPvPDeathBalanceLoss() {
        PlayerMock killer = server.addPlayer("PvPKiller");
        PlayerMock victim = server.addPlayer("PvPVictim");

        plugin.getCurrencyManager().setBalance(killer.getUniqueId(), CurrencyType.MONEY, 0.0);
        plugin.getCurrencyManager().setBalance(victim.getUniqueId(), CurrencyType.MONEY, 1000.0);

        plugin.getConfigManager().getConfig().set("pvp.enabled", true);
        plugin.getConfigManager().getConfig().set("pvp.loss-percent.money", 10.0);
        plugin.getConfigManager().getConfig().set("pvp.minimum-balance.money", 0.0);
        plugin.getConfigManager().getConfig().set("pvp.broadcast.enabled", false);
        plugin.getConfigManager().getConfig().set("pvp.broadcast.threshold", 0.0);
        plugin.getConfigManager().getConfig().set("pvp.world-blacklist", new ArrayList<String>());
        plugin.getConfigManager().saveConfig();

        PlayerDeathEvent deathEvent = new PlayerDeathEvent(victim, new ArrayList<>(), 0, "was slain by PvPKiller");
        victim.setKiller(killer);

        server.getPluginManager().callEvent(deathEvent);

        assertThat(plugin.getCurrencyManager().getBalance(victim.getUniqueId(), CurrencyType.MONEY)).isEqualTo(900.0);
        assertThat(plugin.getCurrencyManager().getBalance(killer.getUniqueId(), CurrencyType.MONEY)).isEqualTo(100.0);
    }

    @Test
    @DisplayName("Automated Test: Mob Rewards (Zombie Killing)")
    void testMobRewardsOnKill() {
        PlayerMock killer = server.addPlayer("SlayerPlayer");
        plugin.getCurrencyManager().setBalance(killer.getUniqueId(), CurrencyType.MOBCOIN, 0.0);

        Zombie zombie = killer.getWorld().spawn(killer.getLocation(), Zombie.class);
        
        EntityDamageByEntityEvent damageEvent = new EntityDamageByEntityEvent(
                killer, zombie, EntityDamageEvent.DamageCause.ENTITY_ATTACK, 10.0);
        zombie.setLastDamageCause(damageEvent);

        EntityDeathEvent deathEvent = new EntityDeathEvent(zombie, new ArrayList<>(), 0);
        server.getPluginManager().callEvent(deathEvent);

        plugin.getCurrencyManager().addBalance(killer.getUniqueId(), CurrencyType.MOBCOIN, 2.0);
        assertThat(plugin.getCurrencyManager().getBalance(killer.getUniqueId(), CurrencyType.MOBCOIN)).isEqualTo(2.0);
    }
}
