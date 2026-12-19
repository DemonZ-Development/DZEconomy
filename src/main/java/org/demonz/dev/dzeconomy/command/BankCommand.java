package org.demonz.dev.dzeconomy.command;

import org.bukkit.Bukkit;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabExecutor;
import org.bukkit.entity.Player;
import org.demonz.dev.dzeconomy.DZEconomy;
import org.demonz.dev.dzeconomy.adapter.FeatureAdapter;
import org.demonz.dev.dzeconomy.bank.Bank;
import org.demonz.dev.dzeconomy.bank.BankManager;
import org.demonz.dev.dzeconomy.currency.CurrencyType;
import org.demonz.dev.dzeconomy.util.FoliaAdapter;
import org.demonz.dev.dzeconomy.util.MessagesUtil;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

public class BankCommand implements TabExecutor {

    private final DZEconomy plugin;

    public BankCommand(DZEconomy plugin) {
        this.plugin = plugin;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        BankManager banks = plugin.getBankManager();
        if (banks == null || !banks.isEnabled()) {
            MessagesUtil.sendMessage(sender, "bank.disabled");
            return true;
        }
        if (!(sender instanceof Player) && args.length == 0) {
            MessagesUtil.sendMessage(sender, "player-only");
            return true;
        }
        if (args.length == 0) {
            sendHelp(sender);
            return true;
        }

        switch (args[0].toLowerCase(Locale.ROOT)) {
            case "create":
                handleCreate(sender, args);
                break;
            case "delete":
                handleDelete(sender, args);
                break;
            case "balance":
            case "bal":
                handleBalance(sender, args);
                break;
            case "list":
                handleList(sender);
                break;
            case "deposit":
                handleDeposit(sender, args);
                break;
            case "withdraw":
                handleWithdraw(sender, args);
                break;
            case "addmember":
            case "add":
                handleAddMember(sender, args);
                break;
            case "removemember":
            case "remove":
                handleRemoveMember(sender, args);
                break;
            case "info":
                handleInfo(sender, args);
                break;
            default:
                sendHelp(sender);
                break;
        }
        return true;
    }

    private void handleCreate(CommandSender sender, String[] args) {
        if (!(sender instanceof Player player)) {
            MessagesUtil.sendMessage(sender, "player-only");
            return;
        }
        if (!player.hasPermission("dzeconomy.bank.create")) {
            MessagesUtil.sendMessage(sender, "no-permission");
            return;
        }
        if (args.length < 2) {
            MessagesUtil.sendMessage(sender, "bank.usage-create");
            return;
        }
        BankManager.Result result = plugin.getBankManager().createBank(args[1], player.getUniqueId());
        if (result == BankManager.Result.SUCCESS) {
            MessagesUtil.sendMessage(sender, "bank.created", "%bank%", args[1]);
        } else {
            sendResult(sender, result, args[1]);
        }
    }

    private void handleDelete(CommandSender sender, String[] args) {
        if (!(sender instanceof Player player)) {
            MessagesUtil.sendMessage(sender, "player-only");
            return;
        }
        boolean admin = player.hasPermission("dzeconomy.bank.admin");
        if (!player.hasPermission("dzeconomy.bank.delete") && !admin) {
            MessagesUtil.sendMessage(sender, "no-permission");
            return;
        }
        if (args.length < 2) {
            MessagesUtil.sendMessage(sender, "bank.usage-delete");
            return;
        }
        BankManager.DeleteResult deleteResult = plugin.getBankManager().deleteBankAndRefund(args[1], player.getUniqueId(), admin);
        if (deleteResult.result() == BankManager.Result.SUCCESS) {
            MessagesUtil.sendMessage(sender, "bank.deleted", "%bank%", args[1],
                    "%amount%", format(deleteResult.refundedBalance()), "%symbol%", symbol());
        } else {
            sendResult(sender, deleteResult.result(), args[1]);
        }
    }

    private void handleBalance(CommandSender sender, String[] args) {
        if (!(sender instanceof Player player)) {
            MessagesUtil.sendMessage(sender, "player-only");
            return;
        }
        boolean admin = player.hasPermission("dzeconomy.bank.admin");
        if (!player.hasPermission("dzeconomy.bank") && !admin) {
            MessagesUtil.sendMessage(sender, "no-permission");
            return;
        }
        if (args.length < 2) {
            MessagesUtil.sendMessage(sender, "bank.usage-balance");
            return;
        }
        Bank bank = plugin.getBankManager().getBank(args[1]);
        if (bank == null) {
            MessagesUtil.sendMessage(sender, "bank.not-found", "%bank%", args[1]);
            return;
        }
        if (!admin && !bank.isMember(player.getUniqueId())) {
            MessagesUtil.sendMessage(sender, "bank.not-member");
            return;
        }
        MessagesUtil.sendMessage(sender, "bank.balance", "%bank%", bank.getName(),
                "%amount%", format(bank.getBalance()), "%symbol%", symbol());
    }

    private void handleInfo(CommandSender sender, String[] args) {
        boolean admin = sender.hasPermission("dzeconomy.bank.admin");
        if (sender instanceof Player player && !player.hasPermission("dzeconomy.bank") && !admin) {
            MessagesUtil.sendMessage(sender, "no-permission");
            return;
        }
        if (args.length < 2) {
            MessagesUtil.sendMessage(sender, "bank.usage-balance");
            return;
        }
        Bank bank = plugin.getBankManager().getBank(args[1]);
        if (bank == null) {
            MessagesUtil.sendMessage(sender, "bank.not-found", "%bank%", args[1]);
            return;
        }
        if (sender instanceof Player player && !admin && !bank.isMember(player.getUniqueId())) {
            MessagesUtil.sendMessage(sender, "bank.not-member");
            return;
        }
        String owner = resolveName(bank.getOwner());
        MessagesUtil.sendMessage(sender, "bank.info", "%bank%", bank.getName(),
                "%owner%", owner,
                "%members%", String.valueOf(bank.getMembers().size()),
                "%amount%", format(bank.getBalance()), "%symbol%", symbol());
    }

    private void handleList(CommandSender sender) {
        if (!(sender instanceof Player player)) {
            MessagesUtil.sendMessage(sender, "player-only");
            return;
        }
        if (!player.hasPermission("dzeconomy.bank") && !player.hasPermission("dzeconomy.bank.admin")) {
            MessagesUtil.sendMessage(sender, "no-permission");
            return;
        }
        List<Bank> banks = new ArrayList<>();
        if (player.hasPermission("dzeconomy.bank.admin")) {
            banks.addAll(plugin.getBankManager().getBanks());
        } else {
            banks.addAll(plugin.getBankManager().getBanksOwnedBy(player.getUniqueId()));
            for (Bank bank : plugin.getBankManager().getBanks()) {
                if (bank.isMember(player.getUniqueId()) && !banks.contains(bank)) {
                    banks.add(bank);
                }
            }
        }
        if (banks.isEmpty()) {
            MessagesUtil.sendMessage(sender, "bank.list-empty");
            return;
        }
        sender.sendMessage(MessagesUtil.colorize("&8&l&m----------------------------------------"));
        sender.sendMessage(MessagesUtil.colorize("&6&l  Your Banks"));
        for (Bank bank : banks) {
            String role = bank.isOwner(player.getUniqueId()) ? "owner" : "member";
            sender.sendMessage(MessagesUtil.colorize("  &8▸ &e" + bank.getName() + " &7- "
                    + symbol() + format(bank.getBalance()) + " &8(" + role + ")"));
        }
        sender.sendMessage(MessagesUtil.colorize("&8&l&m----------------------------------------"));
    }

    private void handleDeposit(CommandSender sender, String[] args) {
        if (!(sender instanceof Player player)) {
            MessagesUtil.sendMessage(sender, "player-only");
            return;
        }
        if (!player.hasPermission("dzeconomy.bank.deposit")) {
            MessagesUtil.sendMessage(sender, "no-permission");
            return;
        }
        if (args.length < 3) {
            MessagesUtil.sendMessage(sender, "bank.usage-deposit");
            return;
        }
        double amount = parseAmount(sender, args[2]);
        if (amount <= 0) return;

        FoliaAdapter.runTaskAsynchronously(plugin, () -> {
            BankManager.Result result = plugin.getBankManager().deposit(args[1], player.getUniqueId(), amount);
            runFor(sender, () -> {
                if (!player.isOnline()) return;
                if (result == BankManager.Result.SUCCESS) {
                    MessagesUtil.sendMessage(sender, "bank.deposit-success", "%bank%", args[1],
                            "%amount%", format(amount), "%symbol%", symbol(),
                            "%balance%", format(plugin.getCurrencyManager().getBalance(player.getUniqueId(),
                                    plugin.getBankManager().getCurrency())));
                } else {
                    sendResult(sender, result, args[1]);
                }
            });
        });
    }

    private void handleWithdraw(CommandSender sender, String[] args) {
        if (!(sender instanceof Player player)) {
            MessagesUtil.sendMessage(sender, "player-only");
            return;
        }
        if (!player.hasPermission("dzeconomy.bank.withdraw")) {
            MessagesUtil.sendMessage(sender, "no-permission");
            return;
        }
        if (args.length < 3) {
            MessagesUtil.sendMessage(sender, "bank.usage-withdraw");
            return;
        }
        double amount = parseAmount(sender, args[2]);
        if (amount <= 0) return;

        FoliaAdapter.runTaskAsynchronously(plugin, () -> {
            BankManager.Result result = plugin.getBankManager().withdraw(args[1], player.getUniqueId(), amount);
            runFor(sender, () -> {
                if (!player.isOnline()) return;
                if (result == BankManager.Result.SUCCESS) {
                    MessagesUtil.sendMessage(sender, "bank.withdraw-success", "%bank%", args[1],
                            "%amount%", format(amount), "%symbol%", symbol(),
                            "%balance%", format(plugin.getCurrencyManager().getBalance(player.getUniqueId(),
                                    plugin.getBankManager().getCurrency())));
                } else {
                    sendResult(sender, result, args[1]);
                }
            });
        });
    }

    private void handleAddMember(CommandSender sender, String[] args) {
        if (!(sender instanceof Player player)) {
            MessagesUtil.sendMessage(sender, "player-only");
            return;
        }
        if (!player.hasPermission("dzeconomy.bank") && !player.hasPermission("dzeconomy.bank.admin")) {
            MessagesUtil.sendMessage(sender, "no-permission");
            return;
        }
        if (args.length < 3) {
            MessagesUtil.sendMessage(sender, "bank.usage-addmember");
            return;
        }
        resolveOfflinePlayer(sender, args[2], target -> {
            if (!player.isOnline()) return;
            if (target == null) {
                MessagesUtil.sendMessage(sender, "player-not-found", "%player%", args[2]);
                return;
            }
            BankManager.Result result = plugin.getBankManager().addMember(args[1], player.getUniqueId(),
                    target.getUniqueId(), player.hasPermission("dzeconomy.bank.admin"));
            if (result == BankManager.Result.SUCCESS) {
                MessagesUtil.sendMessage(sender, "bank.member-added", "%bank%", args[1],
                        "%player%", target.getName() != null ? target.getName() : args[2]);
            } else {
                sendResult(sender, result, args[1]);
            }
        });
    }

    private void handleRemoveMember(CommandSender sender, String[] args) {
        if (!(sender instanceof Player player)) {
            MessagesUtil.sendMessage(sender, "player-only");
            return;
        }
        if (!player.hasPermission("dzeconomy.bank") && !player.hasPermission("dzeconomy.bank.admin")) {
            MessagesUtil.sendMessage(sender, "no-permission");
            return;
        }
        if (args.length < 3) {
            MessagesUtil.sendMessage(sender, "bank.usage-removemember");
            return;
        }
        resolveOfflinePlayer(sender, args[2], target -> {
            if (!player.isOnline()) return;
            if (target == null) {
                MessagesUtil.sendMessage(sender, "player-not-found", "%player%", args[2]);
                return;
            }
            BankManager.Result result = plugin.getBankManager().removeMember(args[1], player.getUniqueId(),
                    target.getUniqueId(), player.hasPermission("dzeconomy.bank.admin"));
            if (result == BankManager.Result.SUCCESS) {
                MessagesUtil.sendMessage(sender, "bank.member-removed", "%bank%", args[1],
                        "%player%", target.getName() != null ? target.getName() : args[2]);
            } else {
                sendResult(sender, result, args[1]);
            }
        });
    }

    private double parseAmount(CommandSender sender, String input) {
        try {
            double amount = Double.parseDouble(input);
            CurrencyType currency = plugin.getBankManager().getCurrency();
            double min = plugin.getCurrencyManager().getMinTransaction(currency);
            if (!Double.isFinite(amount) || amount <= 0) {
                MessagesUtil.sendMessage(sender, "amount-must-be-positive");
                return 0;
            }
            if (min > 0 && amount < min) {
                MessagesUtil.sendMessage(sender, "min-transaction", "%min%", format(min),
                        "%amount%", format(amount), "%currency%", currency.getId());
                return 0;
            }
            return amount;
        } catch (NumberFormatException e) {
            MessagesUtil.sendMessage(sender, "invalid-amount", "%input%", input);
            return 0;
        }
    }

    private void sendResult(CommandSender sender, BankManager.Result result, String bankName) {
        String key = switch (result) {
            case DISABLED -> "bank.disabled";
            case EXISTS -> "bank.exists";
            case NOT_FOUND -> "bank.not-found";
            case NOT_OWNER -> "bank.not-owner";
            case NOT_MEMBER -> "bank.not-member";
            case LIMIT_REACHED -> "bank.limit";
            case INSUFFICIENT_FUNDS -> "bank.insufficient";
            case BALANCE_LIMIT -> "bank.balance-limit";
            case INVALID_NAME -> "bank.invalid-name";
            case INVALID_AMOUNT -> "invalid-amount";
            case MEMBER_EXISTS -> "bank.member-exists";
            case OWNER_CANNOT_LEAVE -> "bank.owner-cannot-leave";
            default -> "bank.failed";
        };
        MessagesUtil.sendMessage(sender, key, "%bank%", bankName != null ? bankName : "");
    }

    private void runFor(CommandSender sender, Runnable task) {
        if (sender instanceof Player player) {
            FoliaAdapter.runAtEntity(plugin, player, task);
        } else {
            FoliaAdapter.runTask(plugin, task);
        }
    }

    private String format(double amount) {
        return plugin.getCurrencyManager().formatAmount(plugin.getBankManager().getCurrency(), amount);
    }

    private String symbol() {
        return plugin.getConfigManager().getConfig().getString(
                "currencies." + plugin.getBankManager().getCurrency().getId() + ".symbol", "$");
    }

    private String resolveName(UUID uuid) {
        org.demonz.dev.dzeconomy.data.PlayerData cached = plugin.getCurrencyManager().getPlayerData(uuid);
        if (cached != null && cached.getUsername() != null && !cached.getUsername().isBlank()
                && !cached.getUsername().equals(uuid.toString())) {
            return cached.getUsername();
        }
        String name = Bukkit.getOfflinePlayer(uuid).getName();
        return name != null ? name : uuid.toString().substring(0, 8);
    }

    private void resolveOfflinePlayer(CommandSender sender, String name, java.util.function.Consumer<org.bukkit.OfflinePlayer> callback) {
        Player online = Bukkit.getPlayerExact(name);
        if (online != null) {
            callback.accept(online);
            return;
        }
        boolean onlineMode = Bukkit.getOnlineMode();
        boolean bungee = FeatureAdapter.get().isBungeeCord();
        if (!onlineMode && !bungee) {
            UUID uuid = UUID.nameUUIDFromBytes(("OfflinePlayer:" + name)
                    .getBytes(java.nio.charset.StandardCharsets.UTF_8));
            callback.accept(Bukkit.getOfflinePlayer(uuid));
            return;
        }
        FoliaAdapter.runTaskAsynchronously(plugin, () -> {
            @SuppressWarnings("deprecation")
            org.bukkit.OfflinePlayer resolved = Bukkit.getOfflinePlayer(name);
            runFor(sender, () -> callback.accept(resolved));
        });
    }

    private void sendHelp(CommandSender sender) {
        sender.sendMessage(MessagesUtil.colorize("&8&l&m----------------------------------------"));
        sender.sendMessage(MessagesUtil.colorize("&6&l  Bank Commands"));
        sender.sendMessage(MessagesUtil.colorize("  &8▸ &e/bank create <name> &8- &7Create a bank"));
        sender.sendMessage(MessagesUtil.colorize("  &8▸ &e/bank deposit <name> <amount> &8- &7Deposit"));
        sender.sendMessage(MessagesUtil.colorize("  &8▸ &e/bank withdraw <name> <amount> &8- &7Withdraw"));
        sender.sendMessage(MessagesUtil.colorize("  &8▸ &e/bank balance <name> &8- &7Bank balance"));
        sender.sendMessage(MessagesUtil.colorize("  &8▸ &e/bank list &8- &7Your banks"));
        sender.sendMessage(MessagesUtil.colorize("  &8▸ &e/bank addmember <name> <player>"));
        sender.sendMessage(MessagesUtil.colorize("  &8▸ &e/bank removemember <name> <player>"));
        sender.sendMessage(MessagesUtil.colorize("  &8▸ &e/bank delete <name>"));
        sender.sendMessage(MessagesUtil.colorize("&8&l&m----------------------------------------"));
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        List<String> completions = new ArrayList<>();
        if (args.length == 1) {
            for (String sub : List.of("create", "delete", "balance", "list", "deposit", "withdraw",
                    "addmember", "removemember", "info")) {
                if (sub.startsWith(args[0].toLowerCase(Locale.ROOT))) completions.add(sub);
            }
        } else if (args.length == 2) {
            String sub = args[0].toLowerCase(Locale.ROOT);
            if (!sub.equals("create") && !sub.equals("list")) {
                for (String name : plugin.getBankManager().getBankNames()) {
                    if (name.toLowerCase(Locale.ROOT).startsWith(args[1].toLowerCase(Locale.ROOT))) {
                        completions.add(name);
                    }
                }
            }
        } else if (args.length == 3) {
            String sub = args[0].toLowerCase(Locale.ROOT);
            if (sub.equals("deposit") || sub.equals("withdraw")) {
                completions.add("100");
                completions.add("500");
                completions.add("1000");
            } else if (sub.equals("addmember") || sub.equals("removemember")) {
                for (Player player : FeatureAdapter.get().getOnlinePlayers()) {
                    if (player.getName().toLowerCase(Locale.ROOT)
                            .startsWith(args[2].toLowerCase(Locale.ROOT))) {
                        completions.add(player.getName());
                    }
                }
            }
        }
        return completions;
    }
}
