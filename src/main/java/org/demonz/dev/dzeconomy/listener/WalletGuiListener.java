package org.demonz.dev.dzeconomy.listener;

import org.bukkit.Bukkit;
import org.bukkit.OfflinePlayer;
import org.bukkit.command.PluginCommand;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.event.player.AsyncPlayerChatEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.demonz.dev.dzeconomy.DZEconomy;
import org.demonz.dev.dzeconomy.bank.Bank;
import org.demonz.dev.dzeconomy.bank.BankManager;
import org.demonz.dev.dzeconomy.command.BaseCurrencyCommand;
import org.demonz.dev.dzeconomy.currency.CurrencyType;
import org.demonz.dev.dzeconomy.gui.BankGui;
import org.demonz.dev.dzeconomy.gui.BankListGui;
import org.demonz.dev.dzeconomy.gui.HistoryGui;
import org.demonz.dev.dzeconomy.gui.TransferConfirmGui;
import org.demonz.dev.dzeconomy.gui.WalletGui;
import org.demonz.dev.dzeconomy.util.FoliaAdapter;
import org.demonz.dev.dzeconomy.util.MessagesUtil;

import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

public class WalletGuiListener implements Listener {

    private static final long PROMPT_TIMEOUT_MS = 30_000L;

    private record PendingInput(String bankKey, String bankName, boolean deposit, long expiresAt) {
    }

    private final DZEconomy plugin;
    private final Map<UUID, PendingInput> pendingInputs = new ConcurrentHashMap<>();

    public WalletGuiListener(DZEconomy plugin) {
        this.plugin = plugin;
    }

    @EventHandler
    public void onClick(InventoryClickEvent event) {
        Object holder = event.getInventory().getHolder();

        if (holder instanceof WalletGui wallet) {
            event.setCancelled(true);
            if (!(event.getWhoClicked() instanceof Player player)) return;
            String action = wallet.actionAt(event.getRawSlot());
            if (action == null) return;
            switch (action) {
                case "close" -> player.closeInventory();
                case "history" -> {
                    if (!player.hasPermission("dzeconomy.money.history")
                            && !player.hasPermission("dzeconomy.mobcoin.history")
                            && !player.hasPermission("dzeconomy.gem.history")
                            && !player.hasPermission("dzeconomy.admin.history")) {
                        MessagesUtil.sendMessage(player, "no-permission");
                        return;
                    }
                    HistoryGui.open(plugin, player, 1);
                }
                case "bank" -> {
                    if (!player.hasPermission("dzeconomy.bank")
                            && !player.hasPermission("dzeconomy.bank.admin")) {
                        MessagesUtil.sendMessage(player, "no-permission");
                        return;
                    }
                    BankListGui.open(plugin, player, 1);
                }
                default -> {
                }
            }
            return;
        }

        if (holder instanceof HistoryGui gui) {
            event.setCancelled(true);
            if (!(event.getWhoClicked() instanceof Player player)) return;
            String action = gui.actionAt(event.getRawSlot());
            if (action == null) return;
            switch (action) {
                case "close" -> player.closeInventory();
                case "wallet" -> {
                    if (!player.hasPermission("dzeconomy.wallet")) {
                        MessagesUtil.sendMessage(player, "no-permission");
                        return;
                    }
                    WalletGui.open(plugin, player);
                }
                case "prev" -> HistoryGui.open(plugin, player, Math.max(1, gui.getPage() - 1));
                case "next" -> HistoryGui.open(plugin, player, gui.getPage() + 1);
                default -> {
                }
            }
            return;
        }

        if (holder instanceof BankListGui gui) {
            event.setCancelled(true);
            if (!(event.getWhoClicked() instanceof Player player)) return;
            String action = gui.actionAt(event.getRawSlot());
            if (action == null) return;
            switch (action) {
                case "close" -> player.closeInventory();
                case "wallet" -> {
                    if (!player.hasPermission("dzeconomy.wallet")) {
                        MessagesUtil.sendMessage(player, "no-permission");
                        return;
                    }
                    WalletGui.open(plugin, player);
                }
                case "prev" -> BankListGui.open(plugin, player, Math.max(1, gui.getPage() - 1));
                case "next" -> BankListGui.open(plugin, player, gui.getPage() + 1);
                default -> {
                    if (action.startsWith("bank:")) {
                        Bank bank = plugin.getBankManager() != null
                                ? plugin.getBankManager().getBank(action.substring("bank:".length())) : null;
                        if (bank != null) {
                            BankGui.open(plugin, player, bank, gui.getPage());
                        } else {
                            BankListGui.open(plugin, player, gui.getPage());
                        }
                    }
                }
            }
            return;
        }

        if (holder instanceof BankGui gui) {
            event.setCancelled(true);
            if (!(event.getWhoClicked() instanceof Player player)) return;
            String action = gui.actionAt(event.getRawSlot());
            if (action == null) return;
            switch (action) {
                case "close" -> player.closeInventory();
                case "back" -> BankListGui.open(plugin, player, gui.getReturnPage());
                case "deposit" -> beginBankPrompt(player, gui.getBank(), true);
                case "withdraw" -> beginBankPrompt(player, gui.getBank(), false);
                default -> {
                }
            }
            return;
        }

        if (holder instanceof TransferConfirmGui gui) {
            event.setCancelled(true);
            if (!(event.getWhoClicked() instanceof Player player)) return;
            String action = gui.actionAt(event.getRawSlot());
            if (action == null) return;
            switch (action) {
                case "cancel" -> {
                    player.closeInventory();
                    MessagesUtil.sendMessage(player, "transfer-cancelled");
                }
                case "confirm" -> {
                    player.closeInventory();
                    executeConfirmedTransfer(gui, player);
                }
                default -> {
                }
            }
        }
    }

    @EventHandler
    public void onDrag(InventoryDragEvent event) {
        Object holder = event.getInventory().getHolder();
        if (holder instanceof WalletGui || holder instanceof HistoryGui || holder instanceof BankListGui
                || holder instanceof BankGui || holder instanceof TransferConfirmGui) {
            event.setCancelled(true);
        }
    }

    @EventHandler
    @SuppressWarnings("deprecation")
    public void onChat(AsyncPlayerChatEvent event) {
        UUID uuid = event.getPlayer().getUniqueId();
        PendingInput pending = pendingInputs.get(uuid);
        if (pending == null) return;
        if (System.currentTimeMillis() > pending.expiresAt()) {
            pendingInputs.remove(uuid);
            return;
        }
        event.setCancelled(true);
        pendingInputs.remove(uuid);

        Player player = event.getPlayer();
        String input = event.getMessage().trim();
        if (input.equalsIgnoreCase("cancel") || input.equalsIgnoreCase("cancelar")) {
            FoliaAdapter.runAtEntity(plugin, player,
                    () -> MessagesUtil.sendMessage(player, "bank.gui-cancelled"));
            return;
        }
        FoliaAdapter.runAtEntity(plugin, player, () -> applyBankPrompt(player, pending, input));
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        pendingInputs.remove(event.getPlayer().getUniqueId());
    }

    private void beginBankPrompt(Player player, Bank bank, boolean deposit) {
        String perm = deposit ? "dzeconomy.bank.deposit" : "dzeconomy.bank.withdraw";
        if (!player.hasPermission(perm) && !player.hasPermission("dzeconomy.bank.admin")) {
            MessagesUtil.sendMessage(player, "no-permission");
            return;
        }
        BankManager manager = plugin.getBankManager();
        if (manager == null || !manager.isEnabled() || bank == null) {
            MessagesUtil.sendMessage(player, "bank.gui-unavailable");
            return;
        }
        player.closeInventory();
        pendingInputs.put(player.getUniqueId(),
                new PendingInput(bank.getKey(), bank.getName(), deposit, System.currentTimeMillis() + PROMPT_TIMEOUT_MS));

        CurrencyType currency = manager.getCurrency();
        double available = deposit
                ? plugin.getCurrencyManager().getBalance(player.getUniqueId(), currency)
                : bank.getBalance();
        String key = deposit ? "bank.gui-deposit-prompt" : "bank.gui-withdraw-prompt";
        MessagesUtil.sendMessage(player, key,
                "%bank%", bank.getName(),
                "%symbol%", symbol(currency),
                "%balance%", plugin.getCurrencyManager().formatAmount(currency, available));
    }

    private void applyBankPrompt(Player player, PendingInput pending, String input) {
        BankManager manager = plugin.getBankManager();
        if (manager == null || !manager.isEnabled()) {
            MessagesUtil.sendMessage(player, "bank.gui-unavailable");
            return;
        }
        Bank bank = manager.getBank(pending.bankKey());
        if (bank == null) {
            MessagesUtil.sendMessage(player, "bank.not-found", "%bank%", pending.bankName());
            return;
        }

        CurrencyType currency = manager.getCurrency();
        double amount;
        if (input.equalsIgnoreCase("all")) {
            amount = pending.deposit()
                    ? plugin.getCurrencyManager().getBalance(player.getUniqueId(), currency)
                    : bank.getBalance();
        } else {
            String sym = symbol(currency);
            String cleaned = input.replace(",", "").replace("$", "");
            if (sym != null && !sym.isEmpty()) {
                cleaned = cleaned.replace(sym, "");
            }
            cleaned = cleaned.trim();
            try {
                amount = Double.parseDouble(cleaned);
            } catch (NumberFormatException e) {
                MessagesUtil.sendMessage(player, "bank.gui-invalid-amount");
                return;
            }
        }
        amount = org.demonz.dev.dzeconomy.util.MoneyUtil.round(amount, plugin.getCurrencyManager().getDecimalPlaces(currency));
        if (!Double.isFinite(amount) || amount <= 0) {
            MessagesUtil.sendMessage(player, "bank.gui-invalid-amount");
            return;
        }

        double finalAmount = amount;
        FoliaAdapter.runTaskAsynchronously(plugin, () -> {
            BankManager.Result result = pending.deposit()
                    ? manager.deposit(pending.bankKey(), player.getUniqueId(), finalAmount)
                    : manager.withdraw(pending.bankKey(), player.getUniqueId(), finalAmount);
            FoliaAdapter.runAtEntity(plugin, player, () -> {
                if (!player.isOnline()) return;
                if (result == BankManager.Result.SUCCESS) {
                    String key = pending.deposit() ? "bank.deposit-success" : "bank.withdraw-success";
                    MessagesUtil.sendMessage(player, key,
                            "%bank%", bank.getName(),
                            "%amount%", plugin.getCurrencyManager().formatAmount(currency, finalAmount),
                            "%symbol%", symbol(currency),
                            "%balance%", plugin.getCurrencyManager().formatAmount(currency,
                                    plugin.getCurrencyManager().getBalance(player.getUniqueId(), currency)));
                } else {
                    sendBankResult(player, result, pending.bankName());
                }
            });
        });
    }

    private void sendBankResult(Player player, BankManager.Result result, String bankName) {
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
            case INVALID_AMOUNT -> "bank.gui-invalid-amount";
            case MEMBER_EXISTS -> "bank.member-exists";
            case OWNER_CANNOT_LEAVE -> "bank.owner-cannot-leave";
            default -> "bank.failed";
        };
        MessagesUtil.sendMessage(player, key, "%bank%", bankName != null ? bankName : "");
    }

    private void executeConfirmedTransfer(TransferConfirmGui gui, Player player) {
        String commandName = switch (gui.getCurrencyType()) {
            case MONEY -> "money";
            case MOBCOIN -> "mobcoin";
            case GEM -> "gem";
        };
        PluginCommand command = Bukkit.getPluginCommand(commandName);
        if (command == null || !(command.getExecutor() instanceof BaseCurrencyCommand executor)) {
            MessagesUtil.sendMessage(player, "transfer-cancelled");
            return;
        }
        OfflinePlayer target = Bukkit.getOfflinePlayer(gui.getTargetUuid());
        FoliaAdapter.runAtEntity(plugin, player,
                () -> executor.executeConfirmedTransfer(player, target, gui.getTargetName(), gui.getAmount()));
    }

    private String symbol(CurrencyType currency) {
        try {
            return plugin.getConfigManager().getConfig()
                    .getString("currencies." + currency.getId().toLowerCase(Locale.ROOT) + ".symbol", "$");
        } catch (Exception e) {
            return "$";
        }
    }
}
