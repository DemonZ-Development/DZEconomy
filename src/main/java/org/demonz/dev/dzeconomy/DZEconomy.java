package org.demonz.dev.dzeconomy;

import org.demonz.dev.dzeconomy.api.DZEconomyAPI;
import org.demonz.dev.dzeconomy.api.DZEconomyAPIImpl;
import org.demonz.dev.dzeconomy.bank.BankManager;
import org.demonz.dev.dzeconomy.command.*;
import org.demonz.dev.dzeconomy.config.ConfigManager;
import org.demonz.dev.dzeconomy.config.ConfigMigrator;
import org.demonz.dev.dzeconomy.currency.CurrencyManager;
import org.demonz.dev.dzeconomy.currency.CurrencyType;
import org.demonz.dev.dzeconomy.integration.LuckPermsIntegration;
import org.demonz.dev.dzeconomy.integration.PlaceholderAPIExpansion;
import org.demonz.dev.dzeconomy.integration.VaultEconomyBridge;
import org.demonz.dev.dzeconomy.listener.*;
import org.demonz.dev.dzeconomy.manager.CombatTagManager;
import org.demonz.dev.dzeconomy.manager.LeaderboardManager;
import org.demonz.dev.dzeconomy.manager.MigrationManager;
import org.demonz.dev.dzeconomy.manager.PayoutManager;
import org.demonz.dev.dzeconomy.manager.RankManager;
import org.demonz.dev.dzeconomy.manager.WebhookManager;
import org.demonz.dev.dzeconomy.rank.Rank;
import org.demonz.dev.dzeconomy.storage.StorageProvider;
import org.demonz.dev.dzeconomy.storage.StorageType;
import org.demonz.dev.dzeconomy.storage.impl.*;
import org.demonz.dev.dzeconomy.sync.RedisSyncManager;
import org.demonz.dev.dzeconomy.task.*;
import org.demonz.dev.dzeconomy.transaction.TransactionManager;
import org.demonz.dev.dzeconomy.update.UpdateManager;
import org.demonz.dev.dzeconomy.util.FoliaAdapter;
import org.demonz.dev.dzeconomy.util.MinecraftVersion;
import org.bstats.bukkit.Metrics;
import org.bstats.charts.AdvancedPie;
import org.bstats.charts.SimplePie;
import org.bukkit.Bukkit;
import org.bukkit.command.PluginCommand;
import org.bukkit.plugin.PluginManager;
import org.bukkit.plugin.java.JavaPlugin;

import java.util.logging.Level;

public class DZEconomy extends JavaPlugin {

    private static volatile DZEconomy instance;
    
    private ConfigManager configManager;
    private StorageProvider storageProvider;
    private CurrencyManager currencyManager;
    private TransactionManager transactionManager;
    private WebhookManager webhookManager;
    private LeaderboardManager leaderboardManager;
    private PayoutManager payoutManager;
    private RedisSyncManager redisSyncManager;
    private RankManager rankManager;
    private BankManager bankManager;
    private CombatTagManager combatTagManager;
    private LuckPermsIntegration luckPermsIntegration;
    private UpdateManager updateManager;
    private MigrationManager migrationManager;
    private DZEconomyAPI api;
    private PlaceholderAPIExpansion placeholderExpansion;
    private EntityDeathListener entityDeathListener;
    private VaultEconomyBridge vaultBridge;

    private org.demonz.dev.dzeconomy.util.FoliaAdapter.FoliaTask autoSaveHandle;
    private org.demonz.dev.dzeconomy.util.FoliaAdapter.FoliaTask dailyResetHandle;
    private org.demonz.dev.dzeconomy.util.FoliaAdapter.FoliaTask requestTimeoutHandle;
    private org.demonz.dev.dzeconomy.util.FoliaAdapter.FoliaTask combatCleanupHandle;
    private org.demonz.dev.dzeconomy.util.FoliaAdapter.FoliaTask updateCheckHandle;
    private org.demonz.dev.dzeconomy.util.FoliaAdapter.FoliaTask interestHandle;
    private InterestTask interestTask;

    private long startupTime;

    @Override
    public void onEnable() {
        instance = this;
        startupTime = System.currentTimeMillis();
        
        printStartupBanner();
        
        configManager = new ConfigManager(this);
        configManager.loadAll();
        
        ConfigMigrator migrator = new ConfigMigrator(this);
        migrator.migrate();
        
        if (!initializeStorage()) {
            getLogger().severe("Failed to initialize storage! Disabling plugin...");
            setEnabled(false);
            return;
        }
        
        this.currencyManager = new CurrencyManager(this);
        this.transactionManager = new TransactionManager(this);
        this.transactionManager.start();
        this.webhookManager = new WebhookManager(this);
        this.leaderboardManager = new LeaderboardManager(this);
        this.payoutManager = new PayoutManager(this);
        this.redisSyncManager = new RedisSyncManager(this);
        this.rankManager = new RankManager(this);
        this.rankManager.loadRanks();
        this.luckPermsIntegration = new LuckPermsIntegration(this);
        this.combatTagManager = new CombatTagManager(this);
        this.migrationManager = new MigrationManager(this);
        this.bankManager = new BankManager(this);
        this.bankManager.load();
        
        this.updateManager = new UpdateManager(this);
        this.api = new DZEconomyAPIImpl();
        Bukkit.getServicesManager().register(DZEconomyAPI.class, this.api, this, org.bukkit.plugin.ServicePriority.Normal);
        
        registerCommands();
        
        registerEvents();
        
        registerIntegrations();
        
        registerMetrics();
        scheduleTasks();
        this.payoutManager.reload();
        this.redisSyncManager.start();
        
        updateManager.checkForUpdates();

        MinecraftVersion serverVersion = MinecraftVersion.detect();
        String platform = FoliaAdapter.isFolia() ? "Folia" : Bukkit.getName();
        String versionText = serverVersion != null ? serverVersion.getDisplayVersion() : Bukkit.getVersion();
        String startupMsg = org.demonz.dev.dzeconomy.util.ColorUtil.translate(
                "&6[DZEconomy] &av" + getDescription().getVersion() + " &7enabled on &b"
                        + platform + " " + versionText);
        String supportMsg = org.demonz.dev.dzeconomy.util.ColorUtil.translate(
                "&6[DZEconomy] &7For support, updates, and bug reports, join our Discord&8: &9https://discord.gg/GYsTt96ypf");
        org.bukkit.command.ConsoleCommandSender console = Bukkit.getConsoleSender();
        if (console != null) {
            console.sendMessage(startupMsg);
            console.sendMessage(supportMsg);
        } else {
            getLogger().info("DZEconomy v" + getDescription().getVersion() + " enabled on " + platform + " " + versionText);
            getLogger().info("For support, updates, and bug reports, join our Discord: https://discord.gg/GYsTt96ypf");
        }

        if (serverVersion != null && serverVersion.isYearBased()) {
            getLogger().info("Year-based Minecraft versioning detected (26.x+); modern code paths are active.");
        } else if (serverVersion != null && serverVersion.isOlderThan(1, 20)) {
            getLogger().warning("DZEconomy 2.4.0 is tested on Minecraft 1.20.4+; version "
                    + serverVersion.getDisplayVersion() + " is not supported.");
        }
    }

    @Override
    public void onDisable() {
        
        FoliaAdapter.cancelTasks(this);
        
        if (currencyManager != null) {
            try {
                currencyManager.saveAllPlayersSync();
            } catch (Exception e) {
                getLogger().log(Level.SEVERE, "Error saving player data during shutdown", e);
            }
        }

        if (transactionManager != null) {
            try {
                transactionManager.shutdown();
            } catch (Exception e) {
                getLogger().log(Level.WARNING, "Error flushing transaction ledger during shutdown", e);
            }
        }

        if (webhookManager != null) {
            webhookManager.shutdown();
        }

        if (bankManager != null) {
            bankManager.shutdown();
        }

        if (payoutManager != null) {
            payoutManager.stop();
        }

        if (redisSyncManager != null) {
            redisSyncManager.stop();
        }

        if (leaderboardManager != null) {
            leaderboardManager.shutdown();
        }
        
        if (storageProvider != null) {
            try {
                storageProvider.close();
            } catch (Exception e) {
                getLogger().log(Level.SEVERE, "Error closing storage provider", e);
            }
        }
        
        if (placeholderExpansion != null) {
            try {
                placeholderExpansion.unregister();
            } catch (Exception e) {
                getLogger().log(Level.WARNING, "Failed to unregister PlaceholderAPI expansion", e);
            }
            placeholderExpansion = null;
        }

        if (this.api != null) {
            try {
                Bukkit.getServicesManager().unregister(DZEconomyAPI.class, this.api);
            } catch (Exception e) {
                getLogger().log(Level.WARNING, "Failed to unregister API service", e);
            }
            this.api = null;
        }

        if (vaultBridge != null) {
            try {
                Bukkit.getServicesManager().unregister(net.milkbowl.vault.economy.Economy.class, vaultBridge);
            } catch (Exception e) {
                getLogger().log(Level.WARNING, "Failed to unregister Vault economy provider", e);
            }
            vaultBridge = null;
        }

        if (luckPermsIntegration != null) {
            try {
                luckPermsIntegration.cleanup();
            } catch (Exception e) {
                getLogger().log(Level.WARNING, "Failed to cleanup LuckPerms integration", e);
            }
        }

        if (rankManager != null) {
            try {
                rankManager.detachAllAttachments();
            } catch (Exception e) {
                getLogger().log(Level.WARNING, "Failed to detach rank permissions", e);
            }
        }

        instance = null;
        getLogger().info("DZEconomy v" + getDescription().getVersion() + " has been disabled. Thank you for using DZEconomy!");
    }
    
    private void printStartupBanner() {
        getLogger().info("Starting DZEconomy v" + getDescription().getVersion() + " by DemonZ Development");
    }
    
    private boolean initializeStorage() {
        String storageType = configManager.getConfig().getString("storage.type", "sqlite").toLowerCase();
        
        switch (storageType) {
            case "mysql":
                storageProvider = new MySQLStorageProvider(this);
                break;
            case "sqlite":
                storageProvider = new SQLiteStorageProvider(this);
                break;
            case "flatfile":
                storageProvider = new FlatFileStorageProvider(this);
                break;
            default:
                getLogger().warning("Unknown storage type: " + storageType + ". Defaulting to SQLite.");
                storageProvider = new SQLiteStorageProvider(this);
                break;
        }
        
        try {
            return storageProvider.initialize();
        } catch (Exception e) {
            getLogger().log(Level.SEVERE, "Failed to initialize " + storageType + " storage", e);
            return false;
        }
    }
    
    private void registerCommands() {
        safeRegisterCommand("money", new MoneyCommand(this));
        safeRegisterCommand("mobcoin", new MobCoinCommand(this));
        safeRegisterCommand("gem", new GemCommand(this));
        safeRegisterCommand("economy", new EconomyCommand(this));
        safeRegisterCommand("bank", new BankCommand(this));
        safeRegisterCommand("wallet", new WalletCommand(this));
    }
    
    private void safeRegisterCommand(String name, org.bukkit.command.CommandExecutor executor) {
        PluginCommand cmd = getCommand(name);
        if (cmd != null) {
            cmd.setExecutor(executor);
            if (executor instanceof org.bukkit.command.TabCompleter) {
                cmd.setTabCompleter((org.bukkit.command.TabCompleter) executor);
            }
        } else {
            getLogger().warning("Command /" + name + " not found in plugin.yml! Skipping registration.");
        }
    }
    
    private void registerEvents() {
        PluginManager pm = Bukkit.getPluginManager();
        pm.registerEvents(new PlayerJoinListener(this), this);
        pm.registerEvents(new PlayerQuitListener(this), this);
        pm.registerEvents(new PlayerDeathListener(this), this);
        entityDeathListener = new EntityDeathListener(this);
        pm.registerEvents(entityDeathListener, this);
        pm.registerEvents(new CombatTagListener(this), this);
        pm.registerEvents(new WalletGuiListener(this), this);
        if (redisSyncManager != null) {
            pm.registerEvents(redisSyncManager, this);
        }
    }
    
    private void registerIntegrations() {
        
        if (Bukkit.getPluginManager().getPlugin("PlaceholderAPI") != null) {
            this.placeholderExpansion = new PlaceholderAPIExpansion(this);
            this.placeholderExpansion.register();
            getLogger().info("PlaceholderAPI integration enabled!");
        }

        if (Bukkit.getPluginManager().getPlugin("Vault") != null) {
            try {
                this.vaultBridge = new VaultEconomyBridge(this);
                Bukkit.getServicesManager().register(net.milkbowl.vault.economy.Economy.class,
                        vaultBridge, this, org.bukkit.plugin.ServicePriority.High);
                getLogger().info("Vault economy provider registered!");
            } catch (Exception | LinkageError e) {
                getLogger().log(Level.WARNING, "Failed to register Vault economy provider", e);
                this.vaultBridge = null;
            }
        }
        
        luckPermsIntegration.setup();
    }
    
    private void scheduleTasks() {
        
        long autoSaveSeconds = configManager.getConfig().getLong("auto-save.interval", 300);
        autoSaveHandle = null;
        if (autoSaveSeconds > 0) {
            long autoSaveInterval = autoSaveSeconds * 20L;
            AutoSaveTask autoSaveTask = new AutoSaveTask(this);
            autoSaveHandle = FoliaAdapter.runTaskTimerAsynchronously(this, autoSaveTask, autoSaveInterval, autoSaveInterval);
        } else {
            getLogger().info("Periodic auto-save disabled (auto-save.interval <= 0); data saves on shutdown.");
        }
        
        DailyResetTask dailyResetTask = new DailyResetTask(this);
        dailyResetHandle = FoliaAdapter.runTaskTimer(this, dailyResetTask, 1200L, 1200L);
        
        long requestTimeoutSeconds = Math.max(10L, Math.min(60L, configManager.getConfig().getLong("request.timeout", 60)));
        long requestTimeout = requestTimeoutSeconds * 20L;
        RequestTimeoutTask requestTimeoutTask = new RequestTimeoutTask(this);
        requestTimeoutHandle = FoliaAdapter.runTaskTimer(this, requestTimeoutTask, requestTimeout, requestTimeout);
        
        combatCleanupHandle = null;
        if (configManager.getConfig().getBoolean("combat-tag.enabled", true)) {
            CombatTagCleanupTask combatTagCleanupTask = new CombatTagCleanupTask(combatTagManager);
            combatCleanupHandle = FoliaAdapter.runTaskTimer(this, combatTagCleanupTask, 100L, 100L);
        }
        
        interestHandle = null;
        interestTask = null;
        if (hasInterestEnabledRank()) {
            interestTask = new InterestTask(this);
            interestHandle = FoliaAdapter.runTaskTimerAsynchronously(this, interestTask, 1200L, 1200L);
        }

        updateCheckHandle = null;
        if (configManager.getConfig().getBoolean("updates.check-enabled", true)) {
            long updateInterval = Math.max(3600L, configManager.getConfig().getLong("updates.check-interval", 21600)) * 20L;
            updateCheckHandle = FoliaAdapter.runTaskTimer(this, () -> {
                if (updateManager != null) {
                    updateManager.checkForUpdates();
                }
            }, 1200L, updateInterval);
        }
    }
    
    public void reloadTasks() {
        if (autoSaveHandle != null) autoSaveHandle.cancel();
        if (dailyResetHandle != null) dailyResetHandle.cancel();
        if (requestTimeoutHandle != null) requestTimeoutHandle.cancel();
        if (combatCleanupHandle != null) combatCleanupHandle.cancel();
        if (updateCheckHandle != null) updateCheckHandle.cancel();
        if (interestHandle != null) interestHandle.cancel();
        scheduleTasks();
    }

    private boolean hasInterestEnabledRank() {
        if (rankManager == null) {
            return false;
        }
        try {
            for (Rank rank : rankManager.getAllRanks()) {
                if (rank != null && rank.getInterestSettings().isEnabled()
                        && rank.getInterestSettings().getRate() > 0) {
                    return true;
                }
            }
        } catch (Exception e) {
            getLogger().warning("Failed to check interest ranks: " + e.getMessage());
        }
        return false;
    }
    
    public static DZEconomy getInstance() { return instance; }
    public ConfigManager getConfigManager() { return configManager; }
    public StorageProvider getStorageProvider() { return storageProvider; }
    public CurrencyManager getCurrencyManager() { return currencyManager; }
    public TransactionManager getTransactionManager() { return transactionManager; }
    public WebhookManager getWebhookManager() { return webhookManager; }
    public LeaderboardManager getLeaderboardManager() { return leaderboardManager; }
    public PayoutManager getPayoutManager() { return payoutManager; }
    public RedisSyncManager getRedisSyncManager() { return redisSyncManager; }
    public RankManager getRankManager() { return rankManager; }
    public BankManager getBankManager() { return bankManager; }
    public CombatTagManager getCombatTagManager() { return combatTagManager; }
    public LuckPermsIntegration getLuckPermsIntegration() { return luckPermsIntegration; }
    public MigrationManager getMigrationManager() { return migrationManager; }
    public EntityDeathListener getEntityDeathListener() { return entityDeathListener; }
    public DZEconomyAPI getAPI() { return api; }
    public PlaceholderAPIExpansion getPlaceholderExpansion() { return placeholderExpansion; }
    public UpdateManager getUpdateManager() { return updateManager; }
    public InterestTask getInterestTask() { return interestTask; }

    public long getStartupTime() { return startupTime; }

    public boolean isUpdateAvailable() {
        return updateManager != null && updateManager.isUpdateAvailable();
    }

    public String getLatestVersion() {
        return updateManager != null ? updateManager.getLatestVersionNumber() : null;
    }

    public void reloadFeatureManagers() {
        if (transactionManager != null) {
            transactionManager.setEnabled(configManager.getConfig().getBoolean("transactions.enabled", true));
        }
        if (webhookManager != null) webhookManager.reload();
        if (leaderboardManager != null) leaderboardManager.invalidate();
        if (payoutManager != null) payoutManager.reload();
        if (redisSyncManager != null) {
            redisSyncManager.stop();
            redisSyncManager.start();
        }
        if (updateManager != null) {
            updateManager.reload();
        }
    }

    private void registerMetrics() {
        try {
            int pluginId = 31625;
            Metrics metrics = new Metrics(this, pluginId);
            metrics.addCustomChart(new SimplePie("storage_type", () -> {
                String type = configManager.getConfig().getString("storage.type", "sqlite");
                return type == null ? "sqlite" : type.toLowerCase();
            }));
            metrics.addCustomChart(new SimplePie("language", () ->
                    configManager.getConfig().getString("language", "en")));
            metrics.addCustomChart(new SimplePie("transaction_ledger", () ->
                    configManager.getConfig().getBoolean("transactions.enabled", true) ? "enabled" : "disabled"));
            metrics.addCustomChart(new SimplePie("banks_enabled", () ->
                    configManager.getConfig().getBoolean("banks.enabled", false) ? "enabled" : "disabled"));
            metrics.addCustomChart(new SimplePie("webhooks_enabled", () ->
                    configManager.getConfig().getBoolean("webhooks.enabled", false) ? "enabled" : "disabled"));
            metrics.addCustomChart(new SimplePie("redis_sync", () ->
                    configManager.getConfig().getBoolean("sync.enabled", false) ? "enabled" : "disabled"));
            metrics.addCustomChart(new AdvancedPie("enabled_currencies", () -> {
                java.util.Map<String, Integer> values = new java.util.LinkedHashMap<>();
                for (CurrencyType type : CurrencyType.values()) {
                    values.put(type.getId(), configManager.getConfig()
                            .getBoolean("currencies." + type.getId() + ".enabled", true) ? 1 : 0);
                }
                return values;
            }));
        } catch (Exception | LinkageError e) {
            getLogger().log(Level.WARNING, "bStats metrics failed to initialize, skipping", e);
        }
    }

    public StorageProvider createStorageProvider(StorageType type) {
        switch (type) {
            case SQLITE:
                return new SQLiteStorageProvider(this);
            case MYSQL:
                return new MySQLStorageProvider(this);
            case FLATFILE:
                return new FlatFileStorageProvider(this);
            default:
                throw new IllegalArgumentException("Unknown storage type: " + type);
        }
    }
}
