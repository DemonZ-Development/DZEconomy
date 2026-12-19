package org.demonz.dev.dzeconomy.integration;

import org.demonz.dev.dzeconomy.DZEconomy;
import org.demonz.dev.dzeconomy.bank.Bank;
import org.demonz.dev.dzeconomy.bank.BankManager;
import org.demonz.dev.dzeconomy.currency.CurrencyType;
import net.milkbowl.vault.economy.Economy;
import net.milkbowl.vault.economy.EconomyResponse;
import org.bukkit.OfflinePlayer;
import org.bukkit.plugin.Plugin;

import java.util.Collections;
import java.util.List;

/**
 * Exposes the MONEY currency through Vault's Economy service so shop,
 * jobs and rank plugins can hook into DZEconomy transparently.
 */
public class VaultEconomyBridge implements Economy {

    private static final String BANK_NOT_SUPPORTED = "DZEconomy does not support bank accounts";

    private final DZEconomy plugin;

    public VaultEconomyBridge(DZEconomy plugin) {
        this.plugin = plugin;
    }

    private DZEconomy economy() {
        DZEconomy active = DZEconomy.getInstance();
        if (active == null) {
            throw new IllegalStateException("DZEconomy is currently disabled!");
        }
        return active;
    }

    @Override
    public boolean isEnabled() {
        return plugin.isEnabled() && DZEconomy.getInstance() != null;
    }

    @Override
    public String getName() {
        return "DZEconomy";
    }

    @Override
    public boolean hasBankSupport() {
        return economy().getBankManager() != null && economy().getBankManager().isEnabled();
    }

    private boolean moneyEnabled() {
        return economy().getCurrencyManager().isCurrencyEnabled(CurrencyType.MONEY);
    }

    private int moneyScale() {
        return economy().getCurrencyManager().getDecimalPlaces(CurrencyType.MONEY);
    }

    @Override
    public int fractionalDigits() {
        try {
            return Math.max(0, moneyScale());
        } catch (IllegalStateException e) {
            return 2;
        }
    }

    @Override
    public String format(double amount) {
        String symbol = economy().getConfigManager().getConfig().getString("currencies.money.symbol", "$");
        return symbol + org.demonz.dev.dzeconomy.util.MoneyUtil.formatAmount(amount, moneyScale());
    }

    @Override
    public String currencyNamePlural() {
        try {
            return economy().getConfigManager().getConfig().getString("currencies.money.plural", "Dollars");
        } catch (IllegalStateException e) {
            return "Dollars";
        }
    }

    @Override
    public String currencyNameSingular() {
        try {
            return economy().getConfigManager().getConfig().getString("currencies.money.singular", "Dollar");
        } catch (IllegalStateException e) {
            return "Dollar";
        }
    }

    @Override
    public boolean hasAccount(String playerName) {
        if (playerName == null) return false;
        return hasAccount(economy().getServer().getOfflinePlayer(playerName));
    }

    @Override
    public boolean hasAccount(OfflinePlayer player) {
        if (player == null || !moneyEnabled()) return false;
        if (player.isOnline()) return true;
        Double peeked = economy().getCurrencyManager().peekBalance(player.getUniqueId(), CurrencyType.MONEY);
        if (peeked != null) return true;
        try {
            return player.hasPlayedBefore();
        } catch (Exception e) {
            return false;
        }
    }

    @Override
    public boolean hasAccount(String playerName, String worldName) {
        return hasAccount(playerName);
    }

    @Override
    public boolean hasAccount(OfflinePlayer player, String worldName) {
        return hasAccount(player);
    }

    @Override
    public double getBalance(String playerName) {
        if (playerName == null) return 0.0;
        return getBalance(economy().getServer().getOfflinePlayer(playerName));
    }

    @Override
    public double getBalance(OfflinePlayer player) {
        if (player == null || !moneyEnabled()) return 0.0;
        // Never materialize records for names that never had an account.
        Double peeked = economy().getCurrencyManager().peekBalance(player.getUniqueId(), CurrencyType.MONEY);
        return peeked != null ? peeked : 0.0;
    }

    @Override
    public double getBalance(String playerName, String world) {
        return getBalance(playerName);
    }

    @Override
    public double getBalance(OfflinePlayer player, String world) {
        return getBalance(player);
    }

    @Override
    public boolean has(String playerName, double amount) {
        if (!Double.isFinite(amount) || amount < 0 || !moneyEnabled()) return false;
        return org.demonz.dev.dzeconomy.util.MoneyUtil.compare(getBalance(playerName), amount, moneyScale()) >= 0;
    }

    @Override
    public boolean has(OfflinePlayer player, double amount) {
        if (player == null || !Double.isFinite(amount) || amount < 0 || !moneyEnabled()) return false;
        Double peeked = economy().getCurrencyManager().peekBalance(player.getUniqueId(), CurrencyType.MONEY);
        if (peeked == null) return false;
        return org.demonz.dev.dzeconomy.util.MoneyUtil.compare(peeked, amount, moneyScale()) >= 0;
    }

    @Override
    public boolean has(String playerName, String worldName, double amount) {
        return has(playerName, amount);
    }

    @Override
    public boolean has(OfflinePlayer player, String worldName, double amount) {
        return has(player, amount);
    }

    @Override
    public EconomyResponse withdrawPlayer(String playerName, double amount) {
        return withdrawPlayer(economy().getServer().getOfflinePlayer(playerName), amount);
    }

    @Override
    public EconomyResponse withdrawPlayer(OfflinePlayer player, double amount) {
        if (!Double.isFinite(amount) || amount < 0) {
            return new EconomyResponse(0, getBalance(player), EconomyResponse.ResponseType.FAILURE, "Invalid withdrawal amount");
        }
        if (!moneyEnabled()) {
            return new EconomyResponse(0, 0, EconomyResponse.ResponseType.FAILURE, "Money currency is disabled");
        }
        if (!hasAccount(player)) {
            return new EconomyResponse(0, 0, EconomyResponse.ResponseType.FAILURE, "Account not found");
        }
        boolean success = economy().getCurrencyManager().removeBalance(player.getUniqueId(), CurrencyType.MONEY, amount);
        if (!success) {
            return new EconomyResponse(0, getBalance(player), EconomyResponse.ResponseType.FAILURE, "Insufficient funds");
        }
        return new EconomyResponse(amount, getBalance(player), EconomyResponse.ResponseType.SUCCESS, null);
    }

    @Override
    public EconomyResponse withdrawPlayer(String playerName, String worldName, double amount) {
        return withdrawPlayer(playerName, amount);
    }

    @Override
    public EconomyResponse withdrawPlayer(OfflinePlayer player, String worldName, double amount) {
        return withdrawPlayer(player, amount);
    }

    @Override
    public EconomyResponse depositPlayer(String playerName, double amount) {
        return depositPlayer(economy().getServer().getOfflinePlayer(playerName), amount);
    }

    @Override
    public EconomyResponse depositPlayer(OfflinePlayer player, double amount) {
        if (!Double.isFinite(amount) || amount < 0) {
            return new EconomyResponse(0, getBalance(player), EconomyResponse.ResponseType.FAILURE, "Invalid deposit amount");
        }
        if (!moneyEnabled()) {
            return new EconomyResponse(0, 0, EconomyResponse.ResponseType.FAILURE, "Money currency is disabled");
        }
        if (player == null || !hasAccount(player)) {
            return new EconomyResponse(0, 0, EconomyResponse.ResponseType.FAILURE, "Account not found");
        }
        boolean success = economy().getCurrencyManager().addBalance(player.getUniqueId(), CurrencyType.MONEY, amount);
        if (!success) {
            return new EconomyResponse(0, getBalance(player), EconomyResponse.ResponseType.FAILURE, "Deposit failed");
        }
        return new EconomyResponse(amount, getBalance(player), EconomyResponse.ResponseType.SUCCESS, null);
    }

    @Override
    public EconomyResponse depositPlayer(String playerName, String worldName, double amount) {
        return depositPlayer(playerName, amount);
    }

    @Override
    public EconomyResponse depositPlayer(OfflinePlayer player, String worldName, double amount) {
        return depositPlayer(player, amount);
    }

    @Override
    public EconomyResponse createBank(String name, String player) {
        if (player == null) {
            return new EconomyResponse(0, 0, EconomyResponse.ResponseType.FAILURE, "Unknown player");
        }
        return createBank(name, economy().getServer().getOfflinePlayer(player));
    }

    @Override
    public EconomyResponse createBank(String name, OfflinePlayer player) {
        BankManager banks = economy().getBankManager();
        if (banks == null || !banks.isEnabled()) {
            return new EconomyResponse(0, 0, EconomyResponse.ResponseType.NOT_IMPLEMENTED, BANK_NOT_SUPPORTED);
        }
        if (player == null) {
            return new EconomyResponse(0, 0, EconomyResponse.ResponseType.FAILURE, "Unknown player");
        }
        BankManager.Result result = banks.createBank(name, player.getUniqueId());
        if (result == BankManager.Result.SUCCESS) {
            return new EconomyResponse(0, 0, EconomyResponse.ResponseType.SUCCESS, null);
        }
        return bankFailure(result);
    }

    @Override
    public EconomyResponse deleteBank(String name) {
        BankManager banks = economy().getBankManager();
        if (banks == null || !banks.isEnabled()) {
            return new EconomyResponse(0, 0, EconomyResponse.ResponseType.NOT_IMPLEMENTED, BANK_NOT_SUPPORTED);
        }
        Bank bank = banks.getBank(name);
        if (bank == null) {
            return new EconomyResponse(0, 0, EconomyResponse.ResponseType.FAILURE, "Bank not found");
        }
        BankManager.Result result = banks.deleteBank(name, bank.getOwner(), true);
        if (result == BankManager.Result.SUCCESS) {
            return new EconomyResponse(bank.getBalance(), 0, EconomyResponse.ResponseType.SUCCESS, null);
        }
        return bankFailure(result);
    }

    @Override
    public EconomyResponse bankBalance(String name) {
        BankManager banks = economy().getBankManager();
        if (banks == null || !banks.isEnabled()) {
            return new EconomyResponse(0, 0, EconomyResponse.ResponseType.NOT_IMPLEMENTED, BANK_NOT_SUPPORTED);
        }
        Bank bank = banks.getBank(name);
        if (bank == null) {
            return new EconomyResponse(0, 0, EconomyResponse.ResponseType.FAILURE, "Bank not found");
        }
        return new EconomyResponse(bank.getBalance(), bank.getBalance(), EconomyResponse.ResponseType.SUCCESS, null);
    }

    @Override
    public EconomyResponse bankHas(String name, double amount) {
        EconomyResponse balance = bankBalance(name);
        if (balance.type != EconomyResponse.ResponseType.SUCCESS) {
            return balance;
        }
        if (balance.balance < amount) {
            return new EconomyResponse(0, balance.balance, EconomyResponse.ResponseType.FAILURE, "Insufficient bank funds");
        }
        return new EconomyResponse(amount, balance.balance, EconomyResponse.ResponseType.SUCCESS, null);
    }

    @Override
    public EconomyResponse bankWithdraw(String name, double amount) {
        BankManager banks = economy().getBankManager();
        if (banks == null || !banks.isEnabled()) {
            return new EconomyResponse(0, 0, EconomyResponse.ResponseType.NOT_IMPLEMENTED, BANK_NOT_SUPPORTED);
        }
        BankManager.Result result = banks.bankWithdrawRaw(name, amount);
        if (result != BankManager.Result.SUCCESS) {
            return bankFailure(result);
        }
        Bank bank = banks.getBank(name);
        return new EconomyResponse(amount, bank != null ? bank.getBalance() : 0,
                EconomyResponse.ResponseType.SUCCESS, null);
    }

    @Override
    public EconomyResponse bankDeposit(String name, double amount) {
        BankManager banks = economy().getBankManager();
        if (banks == null || !banks.isEnabled()) {
            return new EconomyResponse(0, 0, EconomyResponse.ResponseType.NOT_IMPLEMENTED, BANK_NOT_SUPPORTED);
        }
        BankManager.Result result = banks.bankDepositRaw(name, amount);
        if (result != BankManager.Result.SUCCESS) {
            return bankFailure(result);
        }
        Bank bank = banks.getBank(name);
        return new EconomyResponse(amount, bank != null ? bank.getBalance() : 0,
                EconomyResponse.ResponseType.SUCCESS, null);
    }

    @Override
    public List<String> getBanks() {
        BankManager banks = economy().getBankManager();
        if (banks == null || !banks.isEnabled()) return Collections.emptyList();
        return banks.getBankNames();
    }

    @Override
    public EconomyResponse isBankOwner(String name, String playerName) {
        if (playerName == null) {
            return new EconomyResponse(0, 0, EconomyResponse.ResponseType.FAILURE, "Unknown player");
        }
        return isBankOwner(name, economy().getServer().getOfflinePlayer(playerName));
    }

    @Override
    public EconomyResponse isBankOwner(String name, OfflinePlayer player) {
        BankManager banks = economy().getBankManager();
        if (banks == null || !banks.isEnabled()) {
            return new EconomyResponse(0, 0, EconomyResponse.ResponseType.NOT_IMPLEMENTED, BANK_NOT_SUPPORTED);
        }
        Bank bank = banks.getBank(name);
        if (bank == null) {
            return new EconomyResponse(0, 0, EconomyResponse.ResponseType.FAILURE, "Bank not found");
        }
        boolean owner = player != null && bank.isOwner(player.getUniqueId());
        return new EconomyResponse(0, bank.getBalance(),
                owner ? EconomyResponse.ResponseType.SUCCESS : EconomyResponse.ResponseType.FAILURE,
                owner ? null : "Not the bank owner");
    }

    @Override
    public EconomyResponse isBankMember(String name, String playerName) {
        if (playerName == null) {
            return new EconomyResponse(0, 0, EconomyResponse.ResponseType.FAILURE, "Unknown player");
        }
        return isBankMember(name, economy().getServer().getOfflinePlayer(playerName));
    }

    @Override
    public EconomyResponse isBankMember(String name, OfflinePlayer player) {
        BankManager banks = economy().getBankManager();
        if (banks == null || !banks.isEnabled()) {
            return new EconomyResponse(0, 0, EconomyResponse.ResponseType.NOT_IMPLEMENTED, BANK_NOT_SUPPORTED);
        }
        Bank bank = banks.getBank(name);
        if (bank == null) {
            return new EconomyResponse(0, 0, EconomyResponse.ResponseType.FAILURE, "Bank not found");
        }
        boolean member = player != null && bank.isMember(player.getUniqueId());
        return new EconomyResponse(0, bank.getBalance(),
                member ? EconomyResponse.ResponseType.SUCCESS : EconomyResponse.ResponseType.FAILURE,
                member ? null : "Not a bank member");
    }

    private EconomyResponse bankFailure(BankManager.Result result) {
        String message = switch (result) {
            case DISABLED -> BANK_NOT_SUPPORTED;
            case EXISTS -> "Bank already exists";
            case NOT_FOUND -> "Bank not found";
            case NOT_OWNER -> "Only the bank owner can do that";
            case NOT_MEMBER -> "Not a bank member";
            case LIMIT_REACHED -> "Bank limit reached";
            case INSUFFICIENT_FUNDS -> "Insufficient funds";
            case BALANCE_LIMIT -> "Balance limit reached";
            case INVALID_NAME -> "Invalid bank name";
            case INVALID_AMOUNT -> "Invalid bank amount";
            case MEMBER_EXISTS -> "Player is already a member";
            case OWNER_CANNOT_LEAVE -> "The owner cannot leave the bank";
            default -> "Bank operation failed";
        };
        return new EconomyResponse(0, 0, EconomyResponse.ResponseType.FAILURE, message);
    }

    @Override
    public boolean createPlayerAccount(String playerName) {
        if (playerName == null) return false;
        return createPlayerAccount(economy().getServer().getOfflinePlayer(playerName));
    }

    @Override
    public boolean createPlayerAccount(OfflinePlayer player) {
        if (player == null || !moneyEnabled()) return false;
        try {
            // Explicit account creation: materialize the record so later
            // deposits succeed even for players who never joined.
            economy().getCurrencyManager().loadPlayerData(player.getUniqueId());
            return true;
        } catch (Exception e) {
            return false;
        }
    }

    @Override
    public boolean createPlayerAccount(String playerName, String worldName) {
        return createPlayerAccount(playerName);
    }

    @Override
    public boolean createPlayerAccount(OfflinePlayer player, String worldName) {
        return createPlayerAccount(player);
    }

    public Plugin getOwningPlugin() {
        return plugin;
    }
}
