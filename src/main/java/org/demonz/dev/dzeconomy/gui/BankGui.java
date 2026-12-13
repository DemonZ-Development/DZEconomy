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

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public class BankGui implements InventoryHolder {

    private final DZEconomy plugin;
    private final Player player;
    private final Bank bank;
    private final int returnPage;
    private final Inventory inventory;
    private final Map<Integer, String> actions = new HashMap<>();

    private BankGui(DZEconomy plugin, Player player, Bank bank, int returnPage) {
        this.plugin = plugin;
        this.player = player;
        this.bank = bank;
        this.returnPage = Math.max(1, returnPage);
        this.inventory = Bukkit.createInventory(this, 27, ColorUtil.translate("&8Bank: " + bank.getName()));
        populate();
    }

    public static BankGui create(DZEconomy plugin, Player player, Bank bank, int returnPage) {
        return new BankGui(plugin, player, bank, returnPage);
    }

    public static void open(DZEconomy plugin, Player player, Bank bank, int returnPage) {
        player.openInventory(new BankGui(plugin, player, bank, returnPage).getInventory());
    }

    private void populate() {
        CurrencyType currency = plugin.getBankManager() != null
                ? plugin.getBankManager().getCurrency() : CurrencyType.MONEY;
        String symbol = currencySymbol(currency);

        ItemStack info = new ItemStack(Material.PAPER);
        ItemMeta infoMeta = info.getItemMeta();
        if (infoMeta != null) {
            infoMeta.setDisplayName(ColorUtil.translate("&6" + bank.getName()));
            List<String> lore = new ArrayList<>();
            lore.add(ColorUtil.translate("&7Owner: &f" + resolvePlayerName(bank.getOwner())));
            lore.add(ColorUtil.translate("&7Balance: &a" + symbol
                    + plugin.getCurrencyManager().formatAmount(currency, bank.getBalance())));
            lore.add(ColorUtil.translate("&7Created: &f" + new SimpleDateFormat("yyyy-MM-dd").format(new Date(bank.getCreatedAt()))));
            lore.add(ColorUtil.translate("&7Members:"));
            for (java.util.UUID member : bank.getMembers()) {
                lore.add(ColorUtil.translate(" &8- &f" + resolvePlayerName(member)));
            }
            infoMeta.setLore(lore);
            info.setItemMeta(infoMeta);
        }
        inventory.setItem(11, info);

        inventory.setItem(13, button(Material.GOLD_INGOT, "&eDeposit"));
        actions.put(13, "deposit");
        inventory.setItem(15, button(Material.IRON_INGOT, "&aWithdraw"));
        actions.put(15, "withdraw");

        inventory.setItem(21, button(Material.ARROW, "&eBack to banks"));
        actions.put(21, "back");
        inventory.setItem(23, button(Material.BARRIER, "&cClose"));
        actions.put(23, "close");
    }

    private ItemStack button(Material material, String name) {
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

    public Bank getBank() {
        return bank;
    }

    public int getReturnPage() {
        return returnPage;
    }

    public String actionAt(int slot) {
        return actions.get(slot);
    }

    @Override
    public Inventory getInventory() {
        return inventory;
    }
}
