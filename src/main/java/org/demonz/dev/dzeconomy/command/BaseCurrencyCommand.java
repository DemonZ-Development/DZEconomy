package org.demonz.dev.dzeconomy.command;

import org.demonz.dev.dzeconomy.DZEconomy;
import org.demonz.dev.dzeconomy.adapter.FeatureAdapter;
import org.demonz.dev.dzeconomy.currency.CurrencyManager;
import org.demonz.dev.dzeconomy.data.CurrencyRequest;
import org.demonz.dev.dzeconomy.currency.CurrencyType;
import org.demonz.dev.dzeconomy.data.PlayerData;
import org.demonz.dev.dzeconomy.config.ConfigManager;
import org.demonz.dev.dzeconomy.gui.TransferConfirmGui;
import org.demonz.dev.dzeconomy.gui.WalletGui;
import org.demonz.dev.dzeconomy.transaction.TransactionRecord;
import org.demonz.dev.dzeconomy.util.MessagesUtil;

import org.bukkit.Bukkit;
import org.bukkit.OfflinePlayer;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabExecutor;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

public abstract class BaseCurrencyCommand implements TabExecutor {

    protected final DZEconomy plugin;
    protected final CurrencyType currencyType;
    protected final String commandName;

    public BaseCurrencyCommand(DZEconomy plugin, CurrencyType currencyType, String commandName) {
        this.plugin = plugin;
        this.currencyType = currencyType;
        this.commandName = commandName;
    }

    protected String fmt(double amount) {
        return plugin.getCurrencyManager().formatAmount(currencyType, amount);
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!plugin.getCurrencyManager().isCurrencyEnabled(currencyType)) {
            MessagesUtil.sendMessage(sender, "currency-disabled", "%currency%", commandName);
            return true;
        }
        if (args.length == 0) {
            handleBalance(sender, new String[0]);
            return true;
        }

        String sub = args[0].toLowerCase();

        switch (sub) {
            case "balance":
            case "bal":
                handleBalance(sender, shiftArgs(args));
                break;
            case "send":
            case "pay":
            case "give":
                handleSend(sender, shiftArgs(args));
                break;
            case "request":
            case "req":
                handleRequest(sender, shiftArgs(args));
                break;
            case "accept":
                handleAccept(sender, shiftArgs(args));
                break;
            case "deny":
            case "reject":
                handleDeny(sender, shiftArgs(args));
                break;
            case "add":
                handleAdd(sender, shiftArgs(args));
                break;
            case "remove":
            case "take":
                handleRemove(sender, shiftArgs(args));
                break;
            case "set":
                handleSet(sender, shiftArgs(args));
                break;
            case "top":
            case "baltop":
                handleTop(sender, shiftArgs(args));
                break;
            case "history":
            case "log":
            case "transactions":
                handleHistory(sender, shiftArgs(args));
                break;
            case "wallet":
            case "gui":
                handleWallet(sender);
                break;
            default:
                sendHelp(sender);
                break;
        }

        return true;
    }

    private void handleBalance(CommandSender sender, String[] args) {
        String perm = "dzeconomy." + commandName + ".balance";
        if (!sender.hasPermission(perm)) {
            MessagesUtil.sendMessage(sender, "no-permission");
            return;
        }

        CurrencyManager cm = plugin.getCurrencyManager();

        if (args.length >= 1) {
            if (!sender.hasPermission("dzeconomy." + commandName + ".balance.others")) {
                MessagesUtil.sendMessage(sender, "no-permission");
                return;
            }

            String targetName = args[0];
            resolveOfflinePlayer(sender, targetName, target -> {
                if (target == null || (!target.hasPlayedBefore() && !target.isOnline() && !cm.playerDataExists(target.getUniqueId()))) {
                    MessagesUtil.sendMessage(sender, "player-not-found", "%player%", targetName);
                    return;
                }

                org.demonz.dev.dzeconomy.util.FoliaAdapter.runTaskAsynchronously(plugin, () -> {
                    double balance = cm.getBalance(target.getUniqueId(), currencyType);
                    boolean isOnline = target.isOnline();
                    if (!isOnline) {
                        cm.unloadPlayerData(target.getUniqueId());
                    }
                    Runnable notifyTask = () -> {
                        MessagesUtil.sendMessage(sender, commandName + "-balance-other",
                                "%player%", target.getName() != null ? target.getName() : targetName,
                                "%amount%", fmt(balance),
                                "%currency%", commandName);
                    };
                    if (sender instanceof Player) {
                        org.demonz.dev.dzeconomy.util.FoliaAdapter.runAtEntity(plugin, (Player) sender, notifyTask);
                    } else {
                        org.demonz.dev.dzeconomy.util.FoliaAdapter.runTask(plugin, notifyTask);
                    }
                });
            });
        } else {
            if (!(sender instanceof Player)) {
                MessagesUtil.sendMessage(sender, "player-only");
                return;
            }
            Player player = (Player) sender;
            double balance = cm.getBalance(player.getUniqueId(), currencyType);
            MessagesUtil.sendMessage(player, commandName + "-balance",
                    "%amount%", fmt(balance),
                    "%currency%", commandName);
        }
    }

    private void handleSend(CommandSender sender, String[] args) {
        if (!(sender instanceof Player)) {
            MessagesUtil.sendMessage(sender, "player-only");
            return;
        }
        Player player = (Player) sender;
        
        String perm = "dzeconomy." + commandName + ".send";
        if (!player.hasPermission(perm)) {
            MessagesUtil.sendMessage(player, "no-permission");
            return;
        }

        if (args.length < 2) {
            MessagesUtil.sendMessage(player, "usage-" + commandName + "-send");
            return;
        }

        String targetName = args[0];
        double amount;
        try {
            amount = Double.parseDouble(args[1]);
        } catch (NumberFormatException e) {
            MessagesUtil.sendMessage(player, "invalid-amount", "%input%", args[1]);
            return;
        }

        if (Double.isNaN(amount) || Double.isInfinite(amount) || amount <= 0) {
            MessagesUtil.sendMessage(player, "amount-must-be-positive");
            return;
        }

        Player onlineTarget = Bukkit.getPlayerExact(targetName);
        if (onlineTarget != null) {
            executeSend(player, onlineTarget, targetName, amount);
            return;
        }

        if (!plugin.getConfigManager().getConfig().getBoolean("transfer.offline-payments.enabled", false)) {
            MessagesUtil.sendMessage(player, "player-not-found", "%player%", targetName);
            return;
        }

        resolveOfflinePlayer(player, targetName, target -> {
            if (target == null
                    || (!target.hasPlayedBefore() && !target.isOnline()
                    && !plugin.getCurrencyManager().playerDataExists(target.getUniqueId()))) {
                MessagesUtil.sendMessage(player, "player-not-found", "%player%", targetName);
                return;
            }
            executeSend(player, target, targetName, amount);
        });
    }

    public void executeConfirmedTransfer(Player sender, OfflinePlayer target, String targetName, double amount) {
        executeSend(sender, target, targetName, amount, true);
    }

    private boolean requiresTransferConfirmation(double amount) {
        double threshold = plugin.getConfigManager().getConfig().getDouble("transfer.confirm-threshold", -1);
        return threshold > 0 && amount >= threshold;
    }

    private void executeSend(Player player, OfflinePlayer target, String targetName, double amount) {
        executeSend(player, target, targetName, amount, false);
    }

    private void executeSend(Player player, OfflinePlayer target, String targetName, double amount, boolean confirmed) {
        ConfigManager config = plugin.getConfigManager();

        if (!config.getConfig().getBoolean("transfer.allow-self-transfer", false)) {
            if (target.getUniqueId().equals(player.getUniqueId())) {
                MessagesUtil.sendMessage(player, "cannot-send-self", "%currency%", commandName);
                return;
            }
        }

        double maxTransaction = config.getConfig().getDouble("transfer.max-transaction",
                config.getConfig().getDouble("currencies." + commandName + ".max-transaction", -1));
        if (maxTransaction > 0 && amount > maxTransaction) {
            MessagesUtil.sendMessage(player, "max-transaction-exceeded",
                    "%max%", fmt(maxTransaction),
                    "%amount%", fmt(amount),
                    "%currency%", commandName);
            return;
        }

        CurrencyManager cm = plugin.getCurrencyManager();
        int scale = cm.getDecimalPlaces(currencyType);
        amount = org.demonz.dev.dzeconomy.util.MoneyUtil.round(amount, scale);
        if (amount <= 0) {
            MessagesUtil.sendMessage(player, "amount-must-be-positive");
            return;
        }
        double minTransaction = cm.getMinTransaction(currencyType);
        if (minTransaction > 0 && amount < minTransaction) {
            MessagesUtil.sendMessage(player, "min-transaction",
                    "%min%", fmt(minTransaction),
                    "%amount%", fmt(amount),
                    "%currency%", commandName);
            return;
        }

        if (!confirmed && requiresTransferConfirmation(amount)) {
            TransferConfirmGui.open(plugin, player, target, targetName, amount, currencyType);
            return;
        }

        long cooldownSeconds = 0;
        if (config.getConfig().getBoolean("transfer.cooldowns.enabled", false)) {
            cooldownSeconds = config.getConfig().getLong("transfer.cooldowns." + commandName, 0);
            double cooldownMult = plugin.getRankManager().getCooldownMultiplier(player.getUniqueId());
            cooldownSeconds = Math.max(0, Math.round(cooldownSeconds * cooldownMult));
        }
        if (cooldownSeconds > 0) {
            PlayerData data = cm.loadPlayerData(player.getUniqueId());
            if (data != null) {
                long lastSend = data.getLastSendTime(currencyType);
                long elapsed = (System.currentTimeMillis() - lastSend) / 1000;
                if (elapsed < cooldownSeconds) {
                    long remaining = cooldownSeconds - elapsed;
                    MessagesUtil.sendMessage(player, "send-cooldown",
                            "%time%", String.valueOf(remaining),
                            "%currency%", commandName);
                    return;
                }
            }
        }

        if (config.getConfig().getBoolean("transfer.block-during-combat", true)
                && cm.isCombatTagged(player.getUniqueId())
                && !plugin.getRankManager().canBypassCombatTag(player.getUniqueId())) {
            MessagesUtil.sendMessage(player, "combat-tagged-send");
            return;
        }

        double dailyLimit = -1;
        if (config.getConfig().getBoolean("transfer.daily-limit.enabled", false)) {
            dailyLimit = config.getConfig().getDouble("transfer.daily-limit." + commandName,
                    config.getConfig().getDouble("currencies." + commandName + ".daily-limit", -1));
            if (dailyLimit > 0) {
                dailyLimit = dailyLimit * plugin.getRankManager().getDailyLimitMultiplier(player.getUniqueId());
            }
        }
        if (dailyLimit > 0) {
            PlayerData senderData = cm.loadPlayerData(player.getUniqueId());
            if (senderData != null) {
                double dailySent = senderData.getDailySent(currencyType);
                int dailyScale = cm.getDecimalPlaces(currencyType);
                if (org.demonz.dev.dzeconomy.util.MoneyUtil.compare(
                        org.demonz.dev.dzeconomy.util.MoneyUtil.add(dailySent, amount, dailyScale), dailyLimit, dailyScale) > 0) {
                    double remaining = Math.max(0.0, org.demonz.dev.dzeconomy.util.MoneyUtil.subtract(dailyLimit, dailySent, dailyScale));
                    MessagesUtil.sendMessage(player, "daily-limit-reached",
                            "%limit%", fmt(dailyLimit),
                            "%remaining%", fmt(remaining),
                            "%currency%", commandName);
                    return;
                }
            }
        }

        boolean wasOnline = target.isOnline();
        String displayName = target.getName() != null ? target.getName() : targetName;
        boolean success = cm.transfer(player.getUniqueId(), target.getUniqueId(), currencyType, amount, dailyLimit);
        if (success) {
            
            cm.executeWithPlayerLock(player.getUniqueId(), () -> {
                PlayerData senderData = cm.loadPlayerData(player.getUniqueId());
                if (senderData != null) {
                    senderData.setLastSendTime(currencyType, System.currentTimeMillis());
                }
            });

            double senderBalance = cm.getBalance(player.getUniqueId(), currencyType);

            MessagesUtil.sendMessage(player, commandName + "-send-success",
                    "%player%", displayName,
                    "%amount%", fmt(amount),
                    "%balance%", fmt(senderBalance),
                    "%currency%", commandName);

            if (wasOnline && target instanceof Player targetPlayer) {
                double receiverBalance = cm.getBalance(target.getUniqueId(), currencyType);
                final double receivedAmount = amount;
                org.demonz.dev.dzeconomy.util.FoliaAdapter.runAtEntity(plugin, targetPlayer, () ->
                        MessagesUtil.sendMessage(targetPlayer, commandName + "-receive",
                                "%player%", player.getName(),
                                "%amount%", fmt(receivedAmount),
                                "%balance%", fmt(receiverBalance),
                                "%currency%", commandName));
            } else {
                MessagesUtil.sendMessage(player, "offline-payment-sent", "%player%", displayName);
                cm.unloadPlayerData(target.getUniqueId());
            }
        } else {
            double failedBalance = cm.getBalance(player.getUniqueId(), currencyType);
            MessagesUtil.sendMessage(player, commandName + "-send-failed",
                    "%player%", displayName,
                    "%amount%", fmt(failedBalance),
                    "%currency%", commandName);
        }
    }

    private void handleHistory(CommandSender sender, String[] args) {
        UUID targetUuid;
        String targetName;
        int page = 1;

        if (args.length == 0 || (args.length == 1 && isNumeric(args[0]))) {
            if (!(sender instanceof Player player)) {
                MessagesUtil.sendMessage(sender, "player-only");
                return;
            }
            if (!player.hasPermission("dzeconomy." + commandName + ".history")
                    && !player.hasPermission("dzeconomy.admin.history")) {
                MessagesUtil.sendMessage(player, "no-permission");
                return;
            }
            targetUuid = player.getUniqueId();
            targetName = player.getName();
            if (args.length == 1) {
                page = parsePage(sender, args[0]);
                if (page < 1) return;
            }
        } else {
            if (!sender.hasPermission("dzeconomy." + commandName + ".history.others")
                    && !sender.hasPermission("dzeconomy.admin.history")) {
                MessagesUtil.sendMessage(sender, "no-permission");
                return;
            }
            targetName = args[0];
            if (args.length >= 2) {
                page = parsePage(sender, args[1]);
                if (page < 1) return;
            }
            CurrencyManager cm = plugin.getCurrencyManager();
            final int requestedPage = page;
            resolveOfflinePlayer(sender, targetName, target -> {
                if (target == null
                        || (!target.hasPlayedBefore() && !target.isOnline()
                        && !cm.playerDataExists(target.getUniqueId()))) {
                    MessagesUtil.sendMessage(sender, "player-not-found", "%player%", targetName);
                    return;
                }
                sendHistory(sender, target.getUniqueId(),
                        target.getName() != null ? target.getName() : targetName, requestedPage);
            });
            return;
        }

        sendHistory(sender, targetUuid, targetName, page);
    }

    private int parsePage(CommandSender sender, String input) {
        try {
            return Math.max(1, Integer.parseInt(input));
        } catch (NumberFormatException e) {
            MessagesUtil.sendMessage(sender, "invalid-page", "%input%", input);
            return -1;
        }
    }

    private boolean isNumeric(String value) {
        if (value == null || value.isBlank()) return false;
        for (int i = 0; i < value.length(); i++) {
            if (!Character.isDigit(value.charAt(i))) return false;
        }
        return true;
    }

    private void sendHistory(CommandSender sender, UUID uuid, String displayName, int page) {
        if (plugin.getTransactionManager() == null || !plugin.getTransactionManager().isEnabled()) {
            MessagesUtil.sendMessage(sender, "history.disabled");
            return;
        }
        int perPage = Math.max(1, plugin.getConfigManager().getConfig()
                .getInt("transactions.history-page-size", 8));
        int offset = (page - 1) * perPage;
        String pattern = plugin.getConfigManager().getConfig()
                .getString("transactions.history-time-format", "MM-dd HH:mm");
        java.text.SimpleDateFormat format;
        try {
            format = new java.text.SimpleDateFormat(pattern);
        } catch (IllegalArgumentException e) {
            format = new java.text.SimpleDateFormat("MM-dd HH:mm");
        }
        final java.text.SimpleDateFormat safeFormat = format;

        plugin.getTransactionManager().getHistory(uuid, perPage, offset).thenAccept(records -> {
            Runnable task = () -> {
                sender.sendMessage(MessagesUtil.colorize("&8&l&m----------------------------------------"));
                sender.sendMessage(MessagesUtil.colorize("&6&l  History &8- &e" + displayName
                        + " &8(&7page " + page + "&8)"));
                if (records.isEmpty()) {
                    sender.sendMessage(MessagesUtil.colorize("  &7No transactions found."));
                } else {
                    for (TransactionRecord record : records) {
                        String counterparty = "";
                        if (record.getCounterparty() != null) {
                            counterparty = " &8-> &7" + resolvePlayerName(record.getCounterparty());
                        }
                        String amountColor = record.getAmount() >= 0 ? "&a+" : "&c-";
                        sender.sendMessage(MessagesUtil.colorize("  &8▸ &7"
                                + safeFormat.format(new java.util.Date(record.getTimestamp()))
                                + " &8| &e" + prettyType(record.getType().name())
                                + counterparty
                                + " &8| " + amountColor + fmt(Math.abs(record.getAmount()))
                                + " &7" + record.getCurrency().getId()
                                + " &8| &7bal &f" + fmt(record.getBalanceAfter())));
                    }
                }
                sender.sendMessage(MessagesUtil.colorize("&8&l&m----------------------------------------"));
            };
            runOnSenderThread(sender, task);
        });
    }

    private String prettyType(String type) {
        String lower = type.toLowerCase(Locale.ROOT).replace('_', ' ');
        return Character.toUpperCase(lower.charAt(0)) + lower.substring(1);
    }

    private void handleWallet(CommandSender sender) {
        if (!(sender instanceof Player player)) {
            MessagesUtil.sendMessage(sender, "player-only");
            return;
        }
        if (!plugin.getConfigManager().getConfig().getBoolean("wallet.enabled", true)) {
            MessagesUtil.sendMessage(sender, "wallet.disabled");
            return;
        }
        if (!player.hasPermission("dzeconomy.wallet")
                && !player.hasPermission("dzeconomy." + commandName + ".wallet")) {
            MessagesUtil.sendMessage(sender, "no-permission");
            return;
        }
        WalletGui.open(plugin, player);
    }

    private void handleRequest(CommandSender sender, String[] args) {
        if (!(sender instanceof Player)) {
            MessagesUtil.sendMessage(sender, "player-only");
            return;
        }
        Player player = (Player) sender;
        
        String perm = "dzeconomy." + commandName + ".request";
        if (!player.hasPermission(perm)) {
            MessagesUtil.sendMessage(player, "no-permission");
            return;
        }

        if (args.length < 2) {
            MessagesUtil.sendMessage(player, "usage-" + commandName + "-request");
            return;
        }

        String targetName = args[0];
        Player target = Bukkit.getPlayerExact(targetName);
        if (target == null) {
            MessagesUtil.sendMessage(player, "player-not-found", "%player%", targetName);
            return;
        }

        if (target.getUniqueId().equals(player.getUniqueId())) {
            MessagesUtil.sendMessage(player, "cannot-request-self");
            return;
        }

        double amount;
        try {
            amount = Double.parseDouble(args[1]);
        } catch (NumberFormatException e) {
            MessagesUtil.sendMessage(player, "invalid-amount", "%input%", args[1]);
            return;
        }

        if (Double.isNaN(amount) || Double.isInfinite(amount) || amount <= 0) {
            MessagesUtil.sendMessage(player, "amount-must-be-positive");
            return;
        }

        CurrencyManager cm = plugin.getCurrencyManager();

        if (cm.hasPendingRequestWith(player.getUniqueId(), target.getUniqueId())) {
            MessagesUtil.sendMessage(player, "request-already-pending",
                    "%player%", target.getName(),
                    "%currency%", commandName);
            return;
        }

        ConfigManager config = plugin.getConfigManager();
        int maxRequests = config.getConfig().getInt("request.max-pending", 5);
        if (cm.getPendingRequestCount(player.getUniqueId(), currencyType) >= maxRequests) {
            MessagesUtil.sendMessage(player, "max-requests-reached",
                    "%max%", String.valueOf(maxRequests));
            return;
        }

        double minTransaction = cm.getMinTransaction(currencyType);
        if (minTransaction > 0 && amount < minTransaction) {
            MessagesUtil.sendMessage(player, "min-transaction",
                    "%min%", fmt(minTransaction),
                    "%amount%", fmt(amount),
                    "%currency%", commandName);
            return;
        }

        long timeoutSeconds = config.getConfig().getLong("request.timeout", 120);
        CurrencyRequest request = new CurrencyRequest(
                player.getUniqueId(),
                target.getUniqueId(),
                currencyType,
                amount,
                System.currentTimeMillis() + (timeoutSeconds * 1000)
        );

        cm.addRequest(request);

        MessagesUtil.sendMessage(player, commandName + "-request-sent",
                "%player%", target.getName(),
                "%amount%", fmt(amount),
                "%currency%", commandName,
                "%timeout%", String.valueOf(timeoutSeconds));

        MessagesUtil.sendMessage(target, commandName + "-request-received",
                "%player%", player.getName(),
                "%amount%", fmt(amount),
                "%currency%", commandName,
                "%command%", commandName);
    }

    private void handleAccept(CommandSender sender, String[] args) {
        if (!(sender instanceof Player)) {
            MessagesUtil.sendMessage(sender, "player-only");
            return;
        }
        Player player = (Player) sender;
        
        String perm = "dzeconomy." + commandName + ".accept";
        if (!player.hasPermission(perm)) {
            MessagesUtil.sendMessage(player, "no-permission");
            return;
        }

        if (args.length < 1) {
            MessagesUtil.sendMessage(player, "usage-" + commandName + "-accept");
            return;
        }

        String requesterName = args[0];
        Player requester = Bukkit.getPlayerExact(requesterName);
        if (requester == null) {
            MessagesUtil.sendMessage(player, "player-not-found", "%player%", requesterName);
            return;
        }

        CurrencyManager cm = plugin.getCurrencyManager();
        CurrencyRequest request = cm.findRequest(requester.getUniqueId(), player.getUniqueId(), currencyType);

        if (request == null) {
            MessagesUtil.sendMessage(player, "no-request-found",
                    "%player%", requester.getName(),
                    "%currency%", commandName);
            return;
        }

        if (request.isExpired()) {
            cm.removeRequest(player.getUniqueId(), request);
            MessagesUtil.sendMessage(player, "request-expired",
                    "%player%", requester.getName(),
                    "%currency%", commandName);
            return;
        }

        ConfigManager config = plugin.getConfigManager();
        if (config.getConfig().getBoolean("transfer.block-during-combat", true)
                && cm.isCombatTagged(player.getUniqueId())
                && !plugin.getRankManager().canBypassCombatTag(player.getUniqueId())) {
            MessagesUtil.sendMessage(player, "combat-tagged-request");
            return;
        }

        double amount = org.demonz.dev.dzeconomy.util.MoneyUtil.round(request.getAmount(), cm.getDecimalPlaces(currencyType));

        double maxTransaction = config.getConfig().getDouble("transfer.max-transaction",
                config.getConfig().getDouble("currencies." + commandName + ".max-transaction", -1));
        if (maxTransaction > 0 && amount > maxTransaction) {
            MessagesUtil.sendMessage(player, "max-transaction-exceeded",
                    "%max%", fmt(maxTransaction),
                    "%amount%", fmt(amount),
                    "%currency%", commandName);
            return;
        }

        double minTransaction = cm.getMinTransaction(currencyType);
        if (minTransaction > 0 && amount < minTransaction) {
            MessagesUtil.sendMessage(player, "min-transaction",
                    "%min%", fmt(minTransaction),
                    "%amount%", fmt(amount),
                    "%currency%", commandName);
            return;
        }

        long cooldownSeconds = 0;
        if (config.getConfig().getBoolean("transfer.cooldowns.enabled", false)) {
            cooldownSeconds = config.getConfig().getLong("transfer.cooldowns." + commandName, 0);
            double cooldownMult = plugin.getRankManager().getCooldownMultiplier(player.getUniqueId());
            cooldownSeconds = Math.max(0, Math.round(cooldownSeconds * cooldownMult));
        }
        if (cooldownSeconds > 0) {
            PlayerData data = cm.loadPlayerData(player.getUniqueId());
            if (data != null) {
                long lastSend = data.getLastSendTime(currencyType);
                long elapsed = (System.currentTimeMillis() - lastSend) / 1000;
                if (elapsed < cooldownSeconds) {
                    long remaining = cooldownSeconds - elapsed;
                    MessagesUtil.sendMessage(player, "send-cooldown",
                            "%time%", String.valueOf(remaining),
                            "%currency%", commandName);
                    return;
                }
            }
        }

        double dailyLimit = -1;
        if (config.getConfig().getBoolean("transfer.daily-limit.enabled", false)) {
            dailyLimit = config.getConfig().getDouble("transfer.daily-limit." + commandName,
                    config.getConfig().getDouble("currencies." + commandName + ".daily-limit", -1));
            if (dailyLimit > 0) {
                dailyLimit = dailyLimit * plugin.getRankManager().getDailyLimitMultiplier(player.getUniqueId());
            }
        }
        if (dailyLimit > 0) {
            PlayerData acceptorData = cm.loadPlayerData(player.getUniqueId());
            if (acceptorData != null) {
                double dailySent = acceptorData.getDailySent(currencyType);
                int dailyScale = cm.getDecimalPlaces(currencyType);
                if (org.demonz.dev.dzeconomy.util.MoneyUtil.compare(
                        org.demonz.dev.dzeconomy.util.MoneyUtil.add(dailySent, amount, dailyScale), dailyLimit, dailyScale) > 0) {
                    double remaining = Math.max(0.0, org.demonz.dev.dzeconomy.util.MoneyUtil.subtract(dailyLimit, dailySent, dailyScale));
                    MessagesUtil.sendMessage(player, "daily-limit-reached",
                            "%limit%", fmt(dailyLimit),
                            "%remaining%", fmt(remaining),
                            "%currency%", commandName);
                    return;
                }
            }
        }
        cm.removeRequest(player.getUniqueId(), request);
        boolean success = cm.transfer(player.getUniqueId(), requester.getUniqueId(), currencyType, amount, dailyLimit);

        if (success) {
            cm.executeWithPlayerLock(player.getUniqueId(), () -> {
                PlayerData senderData = cm.loadPlayerData(player.getUniqueId());
                if (senderData != null) {
                    senderData.setLastSendTime(currencyType, System.currentTimeMillis());
                }
            });

            double senderBalance = cm.getBalance(player.getUniqueId(), currencyType);
            double receiverBalance = cm.getBalance(requester.getUniqueId(), currencyType);

            MessagesUtil.sendMessage(player, commandName + "-accept-sender",
                    "%player%", requester.getName(),
                    "%amount%", fmt(amount),
                    "%balance%", fmt(senderBalance),
                    "%currency%", commandName);

            org.demonz.dev.dzeconomy.util.FoliaAdapter.runAtEntity(plugin, requester, () ->
                    MessagesUtil.sendMessage(requester, commandName + "-accept-receiver",
                            "%player%", player.getName(),
                            "%amount%", fmt(amount),
                            "%balance%", fmt(receiverBalance),
                            "%currency%", commandName));
        } else {
            if (!request.isExpired()) {
                cm.addRequest(request);
            }
            MessagesUtil.sendMessage(player, commandName + "-accept-failed",
                    "%player%", requester.getName(),
                    "%amount%", fmt(amount),
                    "%currency%", commandName);
        }
    }

    private void handleDeny(CommandSender sender, String[] args) {
        if (!(sender instanceof Player)) {
            MessagesUtil.sendMessage(sender, "player-only");
            return;
        }
        Player player = (Player) sender;
        
        String perm = "dzeconomy." + commandName + ".deny";
        if (!player.hasPermission(perm)) {
            MessagesUtil.sendMessage(player, "no-permission");
            return;
        }

        if (args.length < 1) {
            MessagesUtil.sendMessage(player, "usage-" + commandName + "-deny");
            return;
        }

        String requesterName = args[0];
        Player requester = Bukkit.getPlayerExact(requesterName);
        if (requester == null) {
            MessagesUtil.sendMessage(player, "player-not-found", "%player%", requesterName);
            return;
        }

        CurrencyManager cm = plugin.getCurrencyManager();
        CurrencyRequest request = cm.findRequest(requester.getUniqueId(), player.getUniqueId(), currencyType);

        if (request == null) {
            MessagesUtil.sendMessage(player, "no-request-found",
                    "%player%", requester.getName(),
                    "%currency%", commandName);
            return;
        }

        cm.removeRequest(player.getUniqueId(), request);

        MessagesUtil.sendMessage(player, commandName + "-deny-sender",
                "%player%", requester.getName(),
                "%amount%", fmt(request.getAmount()),
                "%currency%", commandName);

        org.demonz.dev.dzeconomy.util.FoliaAdapter.runAtEntity(plugin, requester, () ->
                MessagesUtil.sendMessage(requester, commandName + "-deny-receiver",
                        "%player%", player.getName(),
                        "%amount%", fmt(request.getAmount()),
                        "%currency%", commandName));
    }

    private void handleAdd(CommandSender sender, String[] args) {
        handleModifyBalance(sender, args, "add",
                commandName + "-add-success", commandName + "-added", commandName + "-add-failed",
                false, (uuid, amount) -> plugin.getCurrencyManager().addBalance(uuid, currencyType, amount,
                        org.demonz.dev.dzeconomy.transaction.TransactionType.ADMIN_ADD));
    }

    private void handleRemove(CommandSender sender, String[] args) {
        handleModifyBalance(sender, args, "remove",
                commandName + "-remove-success", commandName + "-removed", commandName + "-remove-failed",
                false, (uuid, amount) -> plugin.getCurrencyManager().removeBalance(uuid, currencyType, amount,
                        org.demonz.dev.dzeconomy.transaction.TransactionType.ADMIN_REMOVE));
    }

    private void handleSet(CommandSender sender, String[] args) {
        handleModifyBalance(sender, args, "set",
                commandName + "-set-success", commandName + "-set", commandName + "-set-failed",
                true, (uuid, amount) -> plugin.getCurrencyManager().setBalance(uuid, currencyType, amount,
                        org.demonz.dev.dzeconomy.transaction.TransactionType.ADMIN_SET));
    }

    private void handleModifyBalance(CommandSender sender, String[] args, String action,
                                     String successKey, String targetKey, String failKey,
                                     boolean allowZero,
                                     java.util.function.BiFunction<UUID, Double, Boolean> modifier) {
        String perm = "dzeconomy." + commandName + "." + action;
        if (!sender.hasPermission(perm)) {
            MessagesUtil.sendMessage(sender, "no-permission");
            return;
        }

        if (args.length < 2) {
            MessagesUtil.sendMessage(sender, "usage-" + commandName + "-" + action);
            return;
        }

        String targetName = args[0];
        double amount;
        try {
            amount = Double.parseDouble(args[1]);
        } catch (NumberFormatException e) {
            MessagesUtil.sendMessage(sender, "invalid-amount", "%input%", args[1]);
            return;
        }

        if (Double.isNaN(amount) || Double.isInfinite(amount) || amount < 0 || (amount <= 0 && !allowZero)) {
            MessagesUtil.sendMessage(sender, "amount-must-be-positive");
            return;
        }

        CurrencyManager cm = plugin.getCurrencyManager();
        resolveOfflinePlayer(sender, targetName, target -> {
            if (target == null || (!target.hasPlayedBefore() && !target.isOnline() && !cm.playerDataExists(target.getUniqueId()))) {
                MessagesUtil.sendMessage(sender, "player-not-found", "%player%", targetName);
                return;
            }

            org.demonz.dev.dzeconomy.util.FoliaAdapter.runTaskAsynchronously(plugin, () -> {
                boolean success = modifier.apply(target.getUniqueId(), amount);

                if (success) {
                    double newBalance = cm.getBalance(target.getUniqueId(), currencyType);
                    boolean isOnline = target.isOnline();
                    if (!isOnline) {
                        cm.unloadPlayerData(target.getUniqueId());
                    }
                    Runnable notifyTask = () -> {
                        MessagesUtil.sendMessage(sender, successKey,
                                "%player%", target.getName() != null ? target.getName() : targetName,
                                "%amount%", fmt(amount),
                                "%balance%", fmt(newBalance),
                                "%currency%", commandName);

                        if (isOnline && target instanceof Player) {
                            Player targetPlayer = (Player) target;
                            org.demonz.dev.dzeconomy.util.FoliaAdapter.runAtEntity(plugin, targetPlayer, () -> {
                                MessagesUtil.sendMessage(targetPlayer, targetKey,
                                        "%player%", sender.getName(),
                                        "%amount%", fmt(amount),
                                        "%balance%", fmt(newBalance),
                                        "%currency%", commandName);
                            });
                        }
                    };
                    runOnSenderThread(sender, notifyTask);
                } else {
                    runOnSenderThread(sender, () -> {
                        MessagesUtil.sendMessage(sender, failKey,
                                "%player%", target.getName() != null ? target.getName() : targetName,
                                "%amount%", fmt(amount),
                                "%currency%", commandName);
                    });
                }
            });
        });
    }

    private void runOnSenderThread(CommandSender sender, Runnable task) {
        if (sender instanceof Player) {
            org.demonz.dev.dzeconomy.util.FoliaAdapter.runAtEntity(plugin, (Player) sender, task);
        } else {
            org.demonz.dev.dzeconomy.util.FoliaAdapter.runTask(plugin, task);
        }
    }
    protected void resolveOfflinePlayer(String name, java.util.function.Consumer<org.bukkit.OfflinePlayer> callback) {
        resolveOfflinePlayer(null, name, callback);
    }

    protected void resolveOfflinePlayer(CommandSender sender, String name, java.util.function.Consumer<org.bukkit.OfflinePlayer> callback) {
        org.bukkit.entity.Player onlinePlayer = Bukkit.getPlayerExact(name);
        if (onlinePlayer != null) {
            callback.accept(onlinePlayer);
            return;
        }

        boolean onlineMode = Bukkit.getOnlineMode();
        boolean bungeecord = FeatureAdapter.get().isBungeeCord();

        if (!onlineMode && !bungeecord) {
            java.util.UUID offlineUuid = java.util.UUID.nameUUIDFromBytes(("OfflinePlayer:" + name).getBytes(java.nio.charset.StandardCharsets.UTF_8));
            org.bukkit.OfflinePlayer offlinePlayer = Bukkit.getOfflinePlayer(offlineUuid);
            callback.accept(offlinePlayer);
            return;
        }

        org.demonz.dev.dzeconomy.util.FoliaAdapter.runTaskAsynchronously(plugin, () -> {
            @SuppressWarnings("deprecation")
            org.bukkit.OfflinePlayer resolved = Bukkit.getOfflinePlayer(name);
            if (sender != null) {
                runOnSenderThread(sender, () -> callback.accept(resolved));
            } else {
                org.demonz.dev.dzeconomy.util.FoliaAdapter.runTask(plugin, () -> callback.accept(resolved));
            }
        });
    }

    private void handleTop(CommandSender sender, String[] args) {
        String perm = "dzeconomy." + commandName + ".top";
        if (!sender.hasPermission(perm)) {
            MessagesUtil.sendMessage(sender, "no-permission");
            return;
        }

        int pageRaw = 1;
        if (args.length >= 1) {
            try {
                pageRaw = Integer.parseInt(args[0]);
            } catch (NumberFormatException e) {
                MessagesUtil.sendMessage(sender, "invalid-page", "%input%", args[0]);
                return;
            }
        }

        final int page = Math.min(Math.max(pageRaw, 1), 100);
        int perPage = 10;
        
        CurrencyManager cm = plugin.getCurrencyManager();
        
        plugin.getLeaderboardManager().getTop(currencyType, page * perPage).thenAccept(top -> {
            List<Map.Entry<String, Double>> resolvedTop = new ArrayList<>();
            int start = (page - 1) * perPage;
            if (!top.isEmpty()) {
                for (int i = start; i < Math.min(top.size(), start + perPage); i++) {
                    Map.Entry<UUID, Double> entry = top.get(i);
                    resolvedTop.add(new java.util.AbstractMap.SimpleEntry<>(
                            resolvePlayerName(entry.getKey()), entry.getValue()));
                }
            }

            runOnSenderThread(sender, () -> {
                String separator = MessagesUtil.colorize("&8&l&m----------------------------------------");
                String currencyDisplayName = commandName.substring(0, 1).toUpperCase() + commandName.substring(1);

                sender.sendMessage(separator);
                sender.sendMessage(MessagesUtil.colorize("&6&l  " + currencyDisplayName + " Top &8▸ &7Page " + page));

                if (top.isEmpty()) {
                    sender.sendMessage(MessagesUtil.colorize("  &7No data available."));
                } else {
                    int rank = start + 1;
                    for (Map.Entry<String, Double> entry : resolvedTop) {
                        String rankColor = rank == 1 ? "&6" : rank == 2 ? "&7" : rank == 3 ? "&c" : "&e";
                        sender.sendMessage(MessagesUtil.colorize("  " + rankColor + rank + ". &8▸ &7" + entry.getKey() + " &8- &a" + fmt(entry.getValue())));
                        rank++;
                    }
                }

                sender.sendMessage(separator);
            });
        });
    }

    protected String resolvePlayerName(UUID uuid) {
        PlayerData cachedData = plugin.getCurrencyManager().getPlayerData(uuid);
        String cachedName = cachedData != null ? cachedData.getUsername() : null;
        if (cachedName != null && !cachedName.equals(uuid.toString())) {
            return cachedName;
        }
        @SuppressWarnings("deprecation")
        String offlineName = Bukkit.getOfflinePlayer(uuid).getName();
        if (offlineName != null) return offlineName;
        return uuid.toString().substring(0, 8) + "...";
    }

    private void sendHelp(CommandSender sender) {
        String separator = MessagesUtil.colorize("&8&l&m----------------------------------------");
        String currencyDisplayName = commandName.substring(0, 1).toUpperCase() + commandName.substring(1);

        sender.sendMessage(separator);
        sender.sendMessage(MessagesUtil.colorize("&6&l  " + currencyDisplayName + " Commands"));
        sender.sendMessage(MessagesUtil.colorize(""));

        if (sender.hasPermission("dzeconomy." + commandName + ".balance")) {
            sender.sendMessage(MessagesUtil.colorize("  &8▸ &e/" + commandName + " balance [player] &8- &7Check balance"));
        }
        if (sender.hasPermission("dzeconomy." + commandName + ".send")) {
            sender.sendMessage(MessagesUtil.colorize("  &8▸ &e/" + commandName + " send <player> <amount> &8- &7Send " + commandName));
        }
        if (sender.hasPermission("dzeconomy." + commandName + ".request")) {
            sender.sendMessage(MessagesUtil.colorize("  &8▸ &e/" + commandName + " request <player> <amount> &8- &7Request " + commandName));
        }
        if (sender.hasPermission("dzeconomy." + commandName + ".accept")) {
            sender.sendMessage(MessagesUtil.colorize("  &8▸ &e/" + commandName + " accept <player> &8- &7Accept request"));
        }
        if (sender.hasPermission("dzeconomy." + commandName + ".deny")) {
            sender.sendMessage(MessagesUtil.colorize("  &8▸ &e/" + commandName + " deny <player> &8- &7Deny request"));
        }
        if (sender.hasPermission("dzeconomy." + commandName + ".top")) {
            sender.sendMessage(MessagesUtil.colorize("  &8▸ &e/" + commandName + " top [page] &8- &7Balance leaderboard"));
        }
        if (sender.hasPermission("dzeconomy." + commandName + ".history")) {
            sender.sendMessage(MessagesUtil.colorize("  &8▸ &e/" + commandName + " history [player] [page] &8- &7Transaction history"));
        }
        if (sender.hasPermission("dzeconomy.wallet") || sender.hasPermission("dzeconomy." + commandName + ".wallet")) {
            sender.sendMessage(MessagesUtil.colorize("  &8▸ &e/" + commandName + " wallet &8- &7Open your wallet"));
        }
        if (sender.hasPermission("dzeconomy." + commandName + ".add")) {
            sender.sendMessage(MessagesUtil.colorize("  &8▸ &e/" + commandName + " add <player> <amount> &8- &7Add " + commandName));
        }
        if (sender.hasPermission("dzeconomy." + commandName + ".remove")) {
            sender.sendMessage(MessagesUtil.colorize("  &8▸ &e/" + commandName + " remove <player> <amount> &8- &7Remove " + commandName));
        }
        if (sender.hasPermission("dzeconomy." + commandName + ".set")) {
            sender.sendMessage(MessagesUtil.colorize("  &8▸ &e/" + commandName + " set <player> <amount> &8- &7Set " + commandName));
        }

        sender.sendMessage(separator);
    }

    private String[] shiftArgs(String[] args) {
        if (args.length <= 1) return new String[0];
        String[] shifted = new String[args.length - 1];
        System.arraycopy(args, 1, shifted, 0, shifted.length);
        return shifted;
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        List<String> completions = new ArrayList<>();

        if (args.length == 1) {
            List<String> subs = new ArrayList<>();
            if (sender.hasPermission("dzeconomy." + commandName + ".balance")) subs.add("balance");
            if (sender.hasPermission("dzeconomy." + commandName + ".send")) subs.add("send");
            if (sender.hasPermission("dzeconomy." + commandName + ".request")) subs.add("request");
            if (sender.hasPermission("dzeconomy." + commandName + ".accept")) subs.add("accept");
            if (sender.hasPermission("dzeconomy." + commandName + ".deny")) subs.add("deny");
            if (sender.hasPermission("dzeconomy." + commandName + ".add")) subs.add("add");
            if (sender.hasPermission("dzeconomy." + commandName + ".remove")) subs.add("remove");
            if (sender.hasPermission("dzeconomy." + commandName + ".set")) subs.add("set");
            if (sender.hasPermission("dzeconomy." + commandName + ".top")) subs.add("top");
            if (sender.hasPermission("dzeconomy." + commandName + ".history")
                    || sender.hasPermission("dzeconomy." + commandName + ".history.others")) {
                subs.add("history");
            }
            if (sender.hasPermission("dzeconomy.wallet")
                    || sender.hasPermission("dzeconomy." + commandName + ".wallet")) {
                subs.add("wallet");
            }

            String input = args[0].toLowerCase();
            for (String sub : subs) {
                if (sub.startsWith(input)) {
                    completions.add(sub);
                }
            }
        } else if (args.length == 2) {
            String sub = args[0].toLowerCase();
            switch (sub) {
                case "balance":
                case "bal":
                case "send":
                case "pay":
                case "give":
                case "request":
                case "req":
                case "accept":
                case "deny":
                case "reject":
                case "add":
                case "remove":
                case "take":
                case "set":
                    boolean hasPerm = false;
                    switch (sub) {
                        case "balance": case "bal":
                            hasPerm = sender.hasPermission("dzeconomy." + commandName + ".balance.others");
                            break;
                        case "send": case "pay": case "give":
                            hasPerm = sender.hasPermission("dzeconomy." + commandName + ".send");
                            break;
                        case "request": case "req":
                            hasPerm = sender.hasPermission("dzeconomy." + commandName + ".request");
                            break;
                        case "accept":
                            hasPerm = sender.hasPermission("dzeconomy." + commandName + ".accept");
                            break;
                        case "deny": case "reject":
                            hasPerm = sender.hasPermission("dzeconomy." + commandName + ".deny");
                            break;
                        case "add":
                            hasPerm = sender.hasPermission("dzeconomy." + commandName + ".add");
                            break;
                        case "remove": case "take":
                            hasPerm = sender.hasPermission("dzeconomy." + commandName + ".remove");
                            break;
                        case "set":
                            hasPerm = sender.hasPermission("dzeconomy." + commandName + ".set");
                            break;
                    }
                    if (hasPerm) {
                        for (Player p : FeatureAdapter.get().getOnlinePlayers()) {
                            if (sender instanceof Player && !((Player) sender).canSee(p)) {
                                continue;
                            }
                            if (p.getName().toLowerCase().startsWith(args[1].toLowerCase())) {
                                completions.add(p.getName());
                            }
                        }
                    }
                    break;
                case "top":
                case "baltop":
                    if (sender.hasPermission("dzeconomy." + commandName + ".top")) {
                        completions.add("1");
                        completions.add("2");
                        completions.add("3");
                    }
                    break;
                case "history":
                case "log":
                case "transactions":
                    if (sender.hasPermission("dzeconomy." + commandName + ".history.others")
                            || sender.hasPermission("dzeconomy.admin.history")) {
                        for (Player p : FeatureAdapter.get().getOnlinePlayers()) {
                            if (p.getName().toLowerCase().startsWith(args[1].toLowerCase())) {
                                completions.add(p.getName());
                            }
                        }
                    }
                    completions.add("1");
                    completions.add("2");
                    break;
            }
        } else if (args.length == 3) {
            String sub = args[0].toLowerCase();
            boolean hasPerm = false;
            switch (sub) {
                case "send":
                case "pay":
                case "give":
                    hasPerm = sender.hasPermission("dzeconomy." + commandName + ".send");
                    break;
                case "request":
                case "req":
                    hasPerm = sender.hasPermission("dzeconomy." + commandName + ".request");
                    break;
                case "add":
                    hasPerm = sender.hasPermission("dzeconomy." + commandName + ".add");
                    break;
                case "remove":
                case "take":
                    hasPerm = sender.hasPermission("dzeconomy." + commandName + ".remove");
                    break;
                case "set":
                    hasPerm = sender.hasPermission("dzeconomy." + commandName + ".set");
                    break;
            }
            if (hasPerm) {
                completions.add("100");
                completions.add("500");
                completions.add("1000");
            }
        }

        return completions;
    }
}
