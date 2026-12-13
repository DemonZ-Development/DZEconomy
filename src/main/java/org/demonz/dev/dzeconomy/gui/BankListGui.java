package org.demonz.dev.dzeconomy.gui;

import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.demonz.dev.dzeconomy.DZEconomy;
import org.demonz.dev.dzeconomy.bank.Bank;
import org.demonz.dev.dzeconomy.currency.CurrencyType;
import org.demonz.dev.dzeconomy.util.ColorUtil;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public class BankListGui implements InventoryHolder {

    public static final int PAGE_SIZE = 36;

    private final DZEconomy plugin;
    private final Player player;
    private final Inventory inventory;
    private final Map<Integer, String> actions = new HashMap<>();
    private final int page;
    private final int totalPages;

    private BankListGui(DZEconomy plugin, Player player, int page) {
        this.plugin = plugin;
        this.player = player;
        List<Bank> banks = banksFor(player);
        this.totalPages = Math.max(1, (int) Math.ceil((double) Math.max(1, banks.size()) / PAGE_SIZE));
        this.page = Math.min(Math.max(1, page), this.totalPages);
        this.inventory = Bukkit.createInventory(this, 54, ColorUtil.translate("&8Your Banks"));

        int from = (this.page - 1) * PAGE_SIZE;
        int to = Math.min(banks.size(), from + PAGE_SIZE);
        if (banks.isEmpty()) {
            ItemStack empty = new ItemStack(Material.BARRIER);
            ItemMeta meta = empty.getItemMeta();
            if (meta != null) {
                meta.setDisplayName(ColorUtil.translate("&7No bank accounts yet"));
                meta.setLore(List.of(
                        ColorUtil.translate("&7Create one with &e/bank create <name>"),
                        ColorUtil.translate("&7or ask to join an existing bank.")));
                empty.setItemMeta(meta);
            }
            inventory.setItem(22, empty);
        } else {
            int slot = 0;
            for (int i = from; i < to; i++) {
                Bank bank = banks.get(i);
                inventory.setItem(slot, bankItem(bank));
                actions.put(slot, "bank:" + bank.getKey());
                slot++;
            }
        }
        populateNav();
    }

    public static BankListGui create(DZEconomy plugin, Player player, int page) {
        return new BankListGui(plugin, player, page);
    }

    public static void open(DZEconomy plugin, Player player, int page) {
        player.openInventory(new BankListGui(plugin, player, page).getInventory());
    }

    private List<Bank> banksFor(Player player) {
        List<Bank> result = new ArrayList<>();
        if (plugin.getBankManager() == null) return result;
        for (Bank bank : plugin.getBankManager().getBanks()) {
            if (bank.isMember(player.getUniqueId())) {
                result.add(bank);
            }
        }
        result.sort((a, b) -> String.CASE_INSENSITIVE_ORDER.compare(a.getName(), b.getName()));
        return result;
    }

    private ItemStack bankItem(Bank bank) {
        CurrencyType currency = plugin.getBankManager() != null
                ? plugin.getBankManager().getCurrency() : CurrencyType.MONEY;
        String symbol = currencySymbol(currency);
        ItemStack item = new ItemStack(Material.CHEST);
        ItemMeta meta = item.getItemMeta();
        if (meta != null) {
            meta.setDisplayName(ColorUtil.translate("&6" + bank.getName()));
            List<String> lore = new ArrayList<>();
            lore.add(ColorUtil.translate("&7Owner: &f" + resolvePlayerName(bank.getOwner())));
            lore.add(ColorUtil.translate("&7Balance: &a" + symbol
                    + plugin.getCurrencyManager().formatAmount(currency, bank.getBalance())));
            lore.add(ColorUtil.translate("&7Members: &f" + bank.getMembers().size()));
            lore.add(ColorUtil.translate("&eClick to open"));
            meta.setLore(lore);
            item.setItemMeta(meta);
        }
        return item;
    }

    private void populateNav() {
        if (page > 1) {
            inventory.setItem(45, navItem(Material.ARROW, "&ePrevious page"));
            actions.put(45, "prev");
        }
        inventory.setItem(47, navItem(Material.BOOK, "&eBack to wallet"));
        actions.put(47, "wallet");
        inventory.setItem(49, navItem(Material.BARRIER, "&cClose"));
        actions.put(49, "close");
        inventory.setItem(51, navItem(Material.PAPER, "&7Page " + page + " / " + totalPages));
        if (page < totalPages) {
            inventory.setItem(53, navItem(Material.ARROW, "&eNext page"));
            actions.put(53, "next");
        }
    }

    private ItemStack navItem(Material material, String name) {
        ItemStack item = new ItemStack(material);
        ItemMeta meta = item.getItemMeta();
        if (meta != null) {
            meta.setDisplayName(ColorUtil.translate(name));
            item.setItemMeta(meta);
        }
        return item;
    }

    private String currencySymbol(CurrencyType currency) {
        try {
            if (plugin.getConfigManager() != null && plugin.getConfigManager().getConfig() != null) {
                return plugin.getConfigManager().getConfig()
                        .getString("currencies." + currency.getId() + ".symbol", "$");
            }
        } catch (Exception ignored) {
        }
        return "$";
    }

    private String resolvePlayerName(java.util.UUID uuid) {
        String name = Bukkit.getOfflinePlayer(uuid).getName();
        return name != null ? name : "Unknown";
    }

    public Player getPlayer() {
        return player;
    }

    public int getPage() {
        return page;
    }

    public int getTotalPages() {
        return totalPages;
    }

    public String actionAt(int slot) {
        return actions.get(slot);
    }

    @Override
    public Inventory getInventory() {
        return inventory;
    }
}
