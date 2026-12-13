package org.demonz.dev.dzeconomy.gui;

import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.demonz.dev.dzeconomy.DZEconomy;
import org.demonz.dev.dzeconomy.currency.CurrencyType;
import org.demonz.dev.dzeconomy.util.ColorUtil;
import org.demonz.dev.dzeconomy.util.MessagesUtil;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

public class WalletGui implements InventoryHolder {

    private final DZEconomy plugin;
    private final Player player;
    private final Inventory inventory;
    private final Map<Integer, String> actions = new HashMap<>();

    private WalletGui(DZEconomy plugin, Player player) {
        this.plugin = plugin;
        this.player = player;

        int rows = Math.max(3, Math.min(6, plugin.getConfigManager().getConfig()
                .getInt("wallet.rows", 3)));
        this.inventory = Bukkit.createInventory(this, rows * 9,
                ColorUtil.translate(plugin.getConfigManager().getConfig()
                        .getString("wallet.title", "&8Wallet")));

        fillBorder(rows * 9);
        populate();
    }

    public static void open(DZEconomy plugin, Player player) {
        player.openInventory(new WalletGui(plugin, player).getInventory());
    }

    private void fillBorder(int size) {
        Material material = material(plugin.getConfigManager().getConfig()
                .getString("wallet.filler-material", "BLACK_STAINED_GLASS_PANE"), Material.BLACK_STAINED_GLASS_PANE);
        ItemStack filler = new ItemStack(material);
        ItemMeta meta = filler.getItemMeta();
        if (meta != null) {
            meta.setDisplayName(" ");
            filler.setItemMeta(meta);
        }
        for (int i = 0; i < size; i++) {
            inventory.setItem(i, filler);
        }
    }

    private void populate() {
        int slot = 10;
        for (CurrencyType type : CurrencyType.values()) {
            if (!plugin.getCurrencyManager().isCurrencyEnabled(type)) continue;
            slot = nextInnerSlot(slot);
            if (slot < 0) break;

            String id = type.getId().toLowerCase(Locale.ROOT);
            Material material = material(plugin.getConfigManager().getConfig()
                    .getString("wallet.items." + id + ".material", defaultMaterial(type)),
                    Material.GOLD_INGOT);
            double balance = plugin.getCurrencyManager().getBalance(player.getUniqueId(), type);
            String symbol = plugin.getConfigManager().getConfig()
                    .getString("currencies." + id + ".symbol", "$");

            ItemStack item = new ItemStack(material);
            ItemMeta meta = item.getItemMeta();
            if (meta != null) {
                meta.setDisplayName(ColorUtil.translate(plugin.getConfigManager().getConfig()
                        .getString("wallet.items." + id + ".name", "&e" + type.getDisplayName())
                        .replace("%currency%", id)
                        .replace("%balance%", plugin.getCurrencyManager().formatAmount(type, balance))
                        .replace("%symbol%", symbol)));
                List<String> lore = new ArrayList<>();
                for (String line : plugin.getConfigManager().getConfig().getStringList(
                        "wallet.items." + id + ".lore")) {
                    lore.add(ColorUtil.translate(line
                            .replace("%currency%", id)
                            .replace("%balance%", plugin.getCurrencyManager().formatAmount(type, balance))
                            .replace("%symbol%", symbol)));
                }
                if (lore.isEmpty()) {
                    lore.add(ColorUtil.translate("&7Balance: &a" + symbol
                            + plugin.getCurrencyManager().formatAmount(type, balance)));
                }
                meta.setLore(lore);
                item.setItemMeta(meta);
            }
            inventory.setItem(slot, item);
            actions.put(slot, "currency:" + id);
            slot++;
        }

        int historySlot = plugin.getConfigManager().getConfig().getInt("wallet.history-slot", 22);
        if (historySlot > 0 && historySlot < inventory.getSize()) {
            ItemStack history = new ItemStack(material(plugin.getConfigManager().getConfig()
                    .getString("wallet.history-material", "BOOK"), Material.BOOK));
            ItemMeta meta = history.getItemMeta();
            if (meta != null) {
                meta.setDisplayName(ColorUtil.translate(plugin.getConfigManager().getConfig()
                        .getString("wallet.history-name", "&eTransaction History")));
                meta.setLore(List.of(ColorUtil.translate("&7Click to view your recent transactions")));
                history.setItemMeta(meta);
            }
            inventory.setItem(historySlot, history);
            actions.put(historySlot, "history");
        }

        int bankSlot = plugin.getConfigManager().getConfig().getInt("wallet.bank-slot", 23);
        if (plugin.getBankManager() != null && plugin.getBankManager().isEnabled()
                && bankSlot > 0 && bankSlot < inventory.getSize()) {
            ItemStack bank = new ItemStack(material(plugin.getConfigManager().getConfig()
                    .getString("wallet.bank-material", "CHEST"), Material.CHEST));
            ItemMeta meta = bank.getItemMeta();
            if (meta != null) {
                meta.setDisplayName(ColorUtil.translate(plugin.getConfigManager().getConfig()
                        .getString("wallet.bank-name", "&6Your Banks")));
                meta.setLore(List.of(ColorUtil.translate("&7Click to view your bank accounts")));
                bank.setItemMeta(meta);
            }
            inventory.setItem(bankSlot, bank);
            actions.put(bankSlot, "bank");
        }

        int closeSlot = plugin.getConfigManager().getConfig().getInt("wallet.close-slot", 26);
        if (closeSlot > 0 && closeSlot < inventory.getSize()) {
            ItemStack close = new ItemStack(Material.BARRIER);
            ItemMeta meta = close.getItemMeta();
            if (meta != null) {
                meta.setDisplayName(ColorUtil.translate("&cClose"));
                close.setItemMeta(meta);
            }
            inventory.setItem(closeSlot, close);
            actions.put(closeSlot, "close");
        }
    }

    private int nextInnerSlot(int slot) {
        int size = inventory.getSize();
        while (slot < size) {
            int row = slot / 9;
            int col = slot % 9;
            if (row > 0 && row < (size / 9) - 1 && col > 0 && col < 8) {
                return slot;
            }
            slot++;
        }
        return -1;
    }

    private String defaultMaterial(CurrencyType type) {
        return switch (type) {
            case MONEY -> "GOLD_INGOT";
            case MOBCOIN -> "NETHER_STAR";
            case GEM -> "DIAMOND";
        };
    }

    private Material material(String name, Material fallback) {
        if (name == null || name.isBlank()) return fallback;
        Material material = Material.matchMaterial(name.toUpperCase(Locale.ROOT));
        return material != null ? material : fallback;
    }

    public Player getPlayer() {
        return player;
    }

    public String actionAt(int slot) {
        return actions.get(slot);
    }

    @Override
    public Inventory getInventory() {
        return inventory;
    }
}
