package org.demonz.dev.dzeconomy.bank;

import org.bukkit.Bukkit;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.demonz.dev.dzeconomy.DZEconomy;
import org.demonz.dev.dzeconomy.currency.CurrencyType;
import org.demonz.dev.dzeconomy.transaction.TransactionType;
import org.demonz.dev.dzeconomy.util.FoliaAdapter;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.logging.Level;
import java.util.regex.Pattern;

public class BankManager {

    public enum Result {
        SUCCESS,
        DISABLED,
        EXISTS,
        NOT_FOUND,
        NOT_OWNER,
        NOT_MEMBER,
        LIMIT_REACHED,
        INSUFFICIENT_FUNDS,
        BALANCE_LIMIT,
        INVALID_NAME,
        INVALID_AMOUNT,
        MEMBER_EXISTS,
        OWNER_CANNOT_LEAVE
    }

    public record DeleteResult(Result result, double refundedBalance) {
    }

    private static final Pattern NAME_PATTERN = Pattern.compile("[A-Za-z0-9_-]{1,32}");

    private final DZEconomy plugin;
    private final Map<String, Bank> banks = new ConcurrentHashMap<>();
    private File file;

    public BankManager(DZEconomy plugin) {
        this.plugin = plugin;
    }

    public void load() {
        banks.clear();
        this.file = new File(plugin.getDataFolder(), "banks.yml");

        org.demonz.dev.dzeconomy.storage.StorageProvider provider = supportedProvider();
        if (provider == null) {
            loadFromYaml();
            plugin.getLogger().info("Loaded " + banks.size() + " bank account(s).");
            return;
        }

        List<Bank> stored = provider.loadBanks();
        if (stored != null && !stored.isEmpty()) {
            for (Bank bank : stored) {
                banks.put(bank.getKey(), bank);
            }
            plugin.getLogger().info("Loaded " + banks.size() + " bank account(s) from storage.");
            return;
        }

        int imported = loadFromYaml();
        if (imported > 0) {
            if (provider.saveBanks(banks.values())) {
                plugin.getLogger().info("Imported " + imported + " bank account(s) from banks.yml into storage.");
                archiveImportedYaml();
            } else {
                plugin.getLogger().warning("Failed to import banks.yml into storage; banks will retry on next startup.");
            }
        }
    }

    private org.demonz.dev.dzeconomy.storage.StorageProvider supportedProvider() {
        try {
            org.demonz.dev.dzeconomy.storage.StorageProvider provider = plugin.getStorageProvider();
            if (provider != null && provider.supportsBanks()) {
                return provider;
            }
        } catch (Exception ignored) {
        }
        return null;
    }

    private int loadFromYaml() {
        if (file == null || !file.exists()) return 0;

        YamlConfiguration yaml = YamlConfiguration.loadConfiguration(file);
        ConfigurationSection root = yaml.getConfigurationSection("banks");
        if (root == null) return 0;

        int loaded = 0;
        for (String key : root.getKeys(false)) {
            ConfigurationSection section = root.getConfigurationSection(key);
            if (section == null) continue;
            try {
                String name = section.getString("name", key);
                UUID owner = UUID.fromString(section.getString("owner", ""));
                double balance = section.getDouble("balance", 0.0);
                long created = section.getLong("created-at", System.currentTimeMillis());
                Set<UUID> members = new LinkedHashSet<>();
                for (String member : section.getStringList("members")) {
                    try {
                        members.add(UUID.fromString(member));
                    } catch (IllegalArgumentException ignored) {
                    }
                }
                Bank bank = new Bank(name, owner, balance, created, members);
                banks.put(bank.getKey(), bank);
                loaded++;
            } catch (Exception e) {
                plugin.getLogger().warning("Skipping invalid bank entry '" + key + "': " + e.getMessage());
            }
        }
        return loaded;
    }

    private void archiveImportedYaml() {
        try {
            File archived = new File(plugin.getDataFolder(), "banks.yml.imported.bak");
            Files.move(file.toPath(), archived.toPath(), StandardCopyOption.REPLACE_EXISTING);
            plugin.getLogger().info("Legacy banks.yml archived as banks.yml.imported.bak");
            this.file = null;
        } catch (IOException e) {
            plugin.getLogger().warning("Imported banks.yml but could not archive it: " + e.getMessage());
        }
    }

    public boolean isEnabled() {
        return plugin.getConfigManager().getConfig().getBoolean("banks.enabled", false);
    }

    public CurrencyType getCurrency() {
        CurrencyType configured = CurrencyType.fromString(plugin.getConfigManager().getConfig()
                .getString("banks.currency", "money"));
        return configured != null ? configured : CurrencyType.MONEY;
    }

    public Bank getBank(String name) {
        if (name == null) return null;
        return banks.get(name.toLowerCase(Locale.ROOT));
    }

    public List<Bank> getBanks() {
        return new ArrayList<>(banks.values());
    }

    public List<String> getBankNames() {
        List<String> names = new ArrayList<>();
        for (Bank bank : banks.values()) names.add(bank.getName());
        Collections.sort(names, String.CASE_INSENSITIVE_ORDER);
        return names;
    }

    public List<Bank> getBanksOwnedBy(UUID uuid) {
        List<Bank> owned = new ArrayList<>();
        for (Bank bank : banks.values()) {
            if (bank.isOwner(uuid)) owned.add(bank);
        }
        return owned;
    }

    public synchronized void refreshFromStorage() {
        org.demonz.dev.dzeconomy.storage.StorageProvider provider = supportedProvider();
        if (provider == null) return;
        List<Bank> stored = provider.loadBanks();
        banks.clear();
        if (stored != null) {
            for (Bank bank : stored) {
                banks.put(bank.getKey(), bank);
            }
        }
    }

    public synchronized Result createBank(String name, UUID owner) {
        if (!isEnabled()) return Result.DISABLED;
        if (name == null || !NAME_PATTERN.matcher(name).matches()) return Result.INVALID_NAME;
        String key = name.toLowerCase(Locale.ROOT);
        if (banks.containsKey(key)) return Result.EXISTS;

        int max = plugin.getConfigManager().getConfig().getInt("banks.max-per-player", 3);
        if (max > 0 && getBanksOwnedBy(owner).size() >= max) {
            return Result.LIMIT_REACHED;
        }

        Bank created = new Bank(name, owner, 0.0, System.currentTimeMillis(), null);
        banks.put(key, created);
        saveBank(created);
        notifyBankSync();
        return Result.SUCCESS;
    }

    public synchronized Result deleteBank(String name, UUID actor, boolean admin) {
        if (!isEnabled()) return Result.DISABLED;
        Bank bank = getBank(name);
        if (bank == null) return Result.NOT_FOUND;
        if (!admin && !bank.isOwner(actor)) return Result.NOT_OWNER;
        banks.remove(bank.getKey());
        deleteBankFromStorage(bank.getKey());
        notifyBankSync();
        return Result.SUCCESS;
    }

    public synchronized DeleteResult deleteBankAndRefund(String name, UUID actor, boolean admin) {
        if (!isEnabled()) return new DeleteResult(Result.DISABLED, 0.0);
        Bank bank = getBank(name);
        if (bank == null) return new DeleteResult(Result.NOT_FOUND, 0.0);
        if (!admin && !bank.isOwner(actor)) return new DeleteResult(Result.NOT_OWNER, 0.0);

        CurrencyType currency = getCurrency();
        int scale = plugin.getCurrencyManager().getDecimalPlaces(currency);
        double payout = org.demonz.dev.dzeconomy.util.MoneyUtil.round(bank.getBalance(), scale);
        if (payout > 0) {
            double max = plugin.getCurrencyManager().getMaxBalance(currency);
            if (max >= 0 && plugin.getCurrencyManager().getBalance(actor, currency) + payout > max + 1e-9) {
                return new DeleteResult(Result.BALANCE_LIMIT, 0.0);
            }
            if (!plugin.getCurrencyManager().addBalance(actor, currency, payout, TransactionType.BANK_WITHDRAW)) {
                return new DeleteResult(Result.INSUFFICIENT_FUNDS, 0.0);
            }
        }
        banks.remove(bank.getKey());
        deleteBankFromStorage(bank.getKey());
        notifyBankSync();
        return new DeleteResult(Result.SUCCESS, payout);
    }

    public synchronized Result deposit(String name, UUID actor, double amount) {
        if (!isEnabled()) return Result.DISABLED;
        if (!Double.isFinite(amount) || amount <= 0) return Result.INVALID_AMOUNT;
        Bank bank = getBank(name);
        if (bank == null) return Result.NOT_FOUND;
        if (!bank.isMember(actor)
                && !plugin.getConfigManager().getConfig().getBoolean("banks.allow-non-member-deposits", true)) {
            return Result.NOT_MEMBER;
        }

        CurrencyType currency = getCurrency();
        int scale = plugin.getCurrencyManager().getDecimalPlaces(currency);
        double rounded = org.demonz.dev.dzeconomy.util.MoneyUtil.round(amount, scale);
        if (rounded <= 0) return Result.INVALID_AMOUNT;

        if (!plugin.getCurrencyManager().removeBalance(actor, currency, rounded, TransactionType.BANK_DEPOSIT)) {
            return Result.INSUFFICIENT_FUNDS;
        }
        bank.setBalance(org.demonz.dev.dzeconomy.util.MoneyUtil.add(bank.getBalance(), rounded, scale));
        saveBank(bank);
        notifyBankSync();
        return Result.SUCCESS;
    }

    public synchronized Result withdraw(String name, UUID actor, double amount) {
        if (!isEnabled()) return Result.DISABLED;
        if (!Double.isFinite(amount) || amount <= 0) return Result.INVALID_AMOUNT;
        Bank bank = getBank(name);
        if (bank == null) return Result.NOT_FOUND;
        if (!bank.isMember(actor)) return Result.NOT_MEMBER;

        CurrencyType currency = getCurrency();
        int scale = plugin.getCurrencyManager().getDecimalPlaces(currency);
        double rounded = org.demonz.dev.dzeconomy.util.MoneyUtil.round(amount, scale);
        if (rounded <= 0) return Result.INVALID_AMOUNT;
        if (org.demonz.dev.dzeconomy.util.MoneyUtil.compare(bank.getBalance(), rounded, scale) < 0) {
            return Result.INSUFFICIENT_FUNDS;
        }

        double max = plugin.getCurrencyManager().getMaxBalance(currency);
        if (max >= 0 && plugin.getCurrencyManager().getBalance(actor, currency) + rounded > max + 1e-9) {
            return Result.BALANCE_LIMIT;
        }

        double previousBalance = bank.getBalance();
        bank.setBalance(org.demonz.dev.dzeconomy.util.MoneyUtil.subtract(previousBalance, rounded, scale));
        if (!plugin.getCurrencyManager().addBalance(actor, currency, rounded, TransactionType.BANK_WITHDRAW)) {
            bank.setBalance(previousBalance);
            return Result.INSUFFICIENT_FUNDS;
        }
        saveBank(bank);
        notifyBankSync();
        return Result.SUCCESS;
    }

    public synchronized Result bankDepositRaw(String name, double amount) {
        if (!isEnabled()) return Result.DISABLED;
        if (!Double.isFinite(amount) || amount <= 0) return Result.INVALID_AMOUNT;
        Bank bank = getBank(name);
        if (bank == null) return Result.NOT_FOUND;
        CurrencyType currency = getCurrency();
        int scale = plugin.getCurrencyManager().getDecimalPlaces(currency);
        double rounded = org.demonz.dev.dzeconomy.util.MoneyUtil.round(amount, scale);
        if (rounded <= 0) return Result.INVALID_AMOUNT;
        bank.setBalance(org.demonz.dev.dzeconomy.util.MoneyUtil.add(bank.getBalance(), rounded, scale));
        saveBank(bank);
        logBankRaw(bank, currency, TransactionType.BANK_DEPOSIT, rounded, "vault bank deposit: " + bank.getName());
        notifyBankSync();
        return Result.SUCCESS;
    }

    public synchronized Result bankWithdrawRaw(String name, double amount) {
        if (!isEnabled()) return Result.DISABLED;
        if (!Double.isFinite(amount) || amount <= 0) return Result.INVALID_AMOUNT;
        Bank bank = getBank(name);
        if (bank == null) return Result.NOT_FOUND;
        CurrencyType currency = getCurrency();
        int scale = plugin.getCurrencyManager().getDecimalPlaces(currency);
        double rounded = org.demonz.dev.dzeconomy.util.MoneyUtil.round(amount, scale);
        if (rounded <= 0) return Result.INVALID_AMOUNT;
        if (org.demonz.dev.dzeconomy.util.MoneyUtil.compare(bank.getBalance(), rounded, scale) < 0) {
            return Result.INSUFFICIENT_FUNDS;
        }
        bank.setBalance(org.demonz.dev.dzeconomy.util.MoneyUtil.subtract(bank.getBalance(), rounded, scale));
        saveBank(bank);
        logBankRaw(bank, currency, TransactionType.BANK_WITHDRAW, -rounded, "vault bank withdraw: " + bank.getName());
        notifyBankSync();
        return Result.SUCCESS;
    }

    private void logBankRaw(Bank bank, CurrencyType currency, TransactionType type, double delta, String detail) {
        if (plugin.getTransactionManager() == null) return;
        plugin.getTransactionManager().record(org.demonz.dev.dzeconomy.transaction.TransactionRecord.create(
                bank.getOwner(), null, currency, type, delta, bank.getBalance(), detail));
    }

    private void notifyBankSync() {
        if (plugin.getRedisSyncManager() != null) {
            plugin.getRedisSyncManager().publishBankSync();
        }
    }

    public synchronized Result addMember(String name, UUID actor, UUID member, boolean admin) {
        if (!isEnabled()) return Result.DISABLED;
        if (member == null) return Result.NOT_FOUND;
        Bank bank = getBank(name);
        if (bank == null) return Result.NOT_FOUND;
        if (!admin && !bank.isOwner(actor)) return Result.NOT_OWNER;
        if (bank.isMember(member)) return Result.MEMBER_EXISTS;
        bank.addMember(member);
        saveBank(bank);
        notifyBankSync();
        return Result.SUCCESS;
    }

    public synchronized Result removeMember(String name, UUID actor, UUID member, boolean admin) {
        if (!isEnabled()) return Result.DISABLED;
        if (member == null) return Result.NOT_FOUND;
        Bank bank = getBank(name);
        if (bank == null) return Result.NOT_FOUND;
        if (!admin && !bank.isOwner(actor)) return Result.NOT_OWNER;
        if (bank.isOwner(member)) return Result.OWNER_CANNOT_LEAVE;
        if (!bank.removeMember(member)) return Result.NOT_MEMBER;
        saveBank(bank);
        notifyBankSync();
        return Result.SUCCESS;
    }

    public double getTotalBalance() {
        double total = 0.0;
        for (Bank bank : banks.values()) total += bank.getBalance();
        return total;
    }

    public synchronized void replaceAllBanks(java.util.Collection<Bank> replacements) {
        banks.clear();
        if (replacements != null) {
            for (Bank bank : replacements) {
                if (bank != null) {
                    banks.put(bank.getKey(), bank);
                }
            }
        }
        save();
    }

    private synchronized void saveBank(Bank bank) {
        org.demonz.dev.dzeconomy.storage.StorageProvider provider = supportedProvider();
        if (provider != null) {
            if (!provider.saveBank(bank)) {
                plugin.getLogger().log(Level.SEVERE, "Failed to save bank " + bank.getName() + " to storage");
            }
            return;
        }
        save();
    }

    private synchronized void deleteBankFromStorage(String bankKey) {
        org.demonz.dev.dzeconomy.storage.StorageProvider provider = supportedProvider();
        if (provider != null) {
            if (!provider.deleteBank(bankKey)) {
                plugin.getLogger().log(Level.SEVERE, "Failed to delete bank " + bankKey + " from storage");
            }
            return;
        }
        save();
    }

    public synchronized void save() {
        org.demonz.dev.dzeconomy.storage.StorageProvider provider = supportedProvider();
        if (provider != null) {
            if (!provider.saveBanks(banks.values())) {
                plugin.getLogger().log(Level.SEVERE, "Failed to save banks to storage");
            }
            return;
        }
        if (file == null) file = new File(plugin.getDataFolder(), "banks.yml");
        YamlConfiguration yaml = new YamlConfiguration();
        for (Bank bank : banks.values()) {
            String path = "banks." + bank.getKey();
            yaml.set(path + ".name", bank.getName());
            yaml.set(path + ".owner", bank.getOwner().toString());
            yaml.set(path + ".balance", bank.getBalance());
            yaml.set(path + ".created-at", bank.getCreatedAt());
            List<String> members = new ArrayList<>();
            for (UUID member : bank.getMembers()) members.add(member.toString());
            yaml.set(path + ".members", members);
        }

        File temp = new File(plugin.getDataFolder(), "banks.yml.tmp");
        try {
            yaml.save(temp);
            try {
                Files.move(temp.toPath(), file.toPath(), StandardCopyOption.REPLACE_EXISTING,
                        StandardCopyOption.ATOMIC_MOVE);
            } catch (IOException e) {
                Files.move(temp.toPath(), file.toPath(), StandardCopyOption.REPLACE_EXISTING);
            }
        } catch (IOException e) {
            if (temp.exists()) temp.delete();
            plugin.getLogger().log(Level.SEVERE, "Failed to save banks.yml", e);
        }
    }

    public void saveAsync() {
        if (Bukkit.isPrimaryThread()) {
            FoliaAdapter.runTaskAsynchronously(plugin, this::save);
        } else {
            save();
        }
    }

    public void shutdown() {
        save();
        banks.clear();
    }
}
