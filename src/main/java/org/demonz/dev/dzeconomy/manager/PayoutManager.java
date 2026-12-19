package org.demonz.dev.dzeconomy.manager;

import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.demonz.dev.dzeconomy.DZEconomy;
import org.demonz.dev.dzeconomy.currency.CurrencyType;
import org.demonz.dev.dzeconomy.transaction.TransactionType;
import org.demonz.dev.dzeconomy.util.FoliaAdapter;
import org.demonz.dev.dzeconomy.util.MessagesUtil;

import java.util.ArrayList;
import java.util.List;
import java.util.logging.Level;

public class PayoutManager {

    private final DZEconomy plugin;
    private FoliaAdapter.FoliaTask handle;

    public PayoutManager(DZEconomy plugin) {
        this.plugin = plugin;
    }

    public void reload() {
        stop();
        if (plugin.getConfigManager().getConfig().getBoolean("payouts.enabled", false)) {
            start();
        }
    }

    public void start() {
        long minutes = Math.max(1, plugin.getConfigManager().getConfig()
                .getLong("payouts.interval-minutes", 60));
        long ticks = minutes * 60L * 20L;
        if (handle != null) {
            handle.cancel();
        }
        handle = FoliaAdapter.runTaskTimer(plugin, this::runPayout, ticks, ticks);
        plugin.getLogger().info("Recurring payouts enabled every " + minutes + " minute(s).");
    }

    public void stop() {
        if (handle != null) {
            handle.cancel();
            handle = null;
        }
    }

    public int runPayout() {
        if (!plugin.getConfigManager().getConfig().getBoolean("payouts.enabled", false)
                && !plugin.getConfigManager().getConfig().getBoolean("payouts.allow-manual-when-disabled", true)) {
            return 0;
        }
        CurrencyType configured = CurrencyType.fromString(plugin.getConfigManager().getConfig()
                .getString("payouts.currency", "money"));
        final CurrencyType currency = configured != null ? configured : CurrencyType.MONEY;
        if (!plugin.getCurrencyManager().isCurrencyEnabled(currency)) return 0;

        double amount = plugin.getConfigManager().getConfig().getDouble("payouts.amount", 100.0);
        if (!Double.isFinite(amount) || amount <= 0) return 0;

        String permission = plugin.getConfigManager().getConfig().getString("payouts.permission", "");
        boolean notify = plugin.getConfigManager().getConfig().getBoolean("payouts.notify", true);
        int minPlaytime = Math.max(0, plugin.getConfigManager().getConfig()
                .getInt("payouts.min-playtime-minutes", 0));

        List<Player> targets = new ArrayList<>(Bukkit.getOnlinePlayers());

        if (FoliaAdapter.isFolia()) {
            for (Player player : targets) {
                FoliaAdapter.runAtEntity(plugin, player, () ->
                        payIfEligible(player, currency, amount, permission, notify, minPlaytime));
            }
            return targets.size();
        }

        int paid = 0;
        for (Player player : targets) {
            if (payIfEligible(player, currency, amount, permission, notify, minPlaytime)) {
                paid++;
            }
        }
        if (paid > 0) {
            plugin.getLogger().log(Level.INFO, "Recurring payout sent {0} {1} to {2} player(s).",
                    new Object[]{plugin.getCurrencyManager().formatAmount(currency, amount),
                            currency.getId(), paid});
        }
        return paid;
    }

    private boolean payIfEligible(Player player, CurrencyType currency, double amount,
                                  String permission, boolean notify, int minPlaytime) {
        if (player == null || !player.isOnline()) {
            return false;
        }
        if (permission != null && !permission.isBlank()
                && !player.hasPermission(permission)) {
            return false;
        }
        if (minPlaytime > 0 && player.getTicksLived() < minPlaytime * 60L * 20L) {
            return false;
        }
        if (plugin.getCurrencyManager().addBalance(player.getUniqueId(), currency, amount,
                TransactionType.PAYOUT)) {
            if (notify) {
                String symbol = plugin.getConfigManager().getConfig().getString(
                        "currencies." + currency.getId() + ".symbol", currency.getDefaultSymbol());
                FoliaAdapter.runAtEntity(plugin, player, () -> MessagesUtil.sendMessage(player,
                        "payouts.received",
                        "%currency%", currency.getId().toLowerCase(),
                        "%symbol%", symbol,
                        "%amount%", plugin.getCurrencyManager().formatAmount(currency, amount)));
            }
            return true;
        }
        return false;
    }
}
