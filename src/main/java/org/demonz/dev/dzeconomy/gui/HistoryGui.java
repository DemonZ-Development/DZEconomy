package org.demonz.dev.dzeconomy.gui;

import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.demonz.dev.dzeconomy.DZEconomy;
import org.demonz.dev.dzeconomy.transaction.TransactionRecord;
import org.demonz.dev.dzeconomy.util.ColorUtil;
import org.demonz.dev.dzeconomy.util.FoliaAdapter;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

public class HistoryGui implements InventoryHolder {

    public static final int PAGE_SIZE = 36;

    private final DZEconomy plugin;
    private final Player player;
    private final Inventory inventory;
    private final Map<Integer, String> actions = new HashMap<>();
    private int page;
    private int totalPages;

    private HistoryGui(DZEconomy plugin, Player player, int page) {
        this.plugin = plugin;
        this.player = player;
        this.page = Math.max(1, page);
        this.totalPages = 1;
        this.inventory = Bukkit.createInventory(this, 54, ColorUtil.translate("&8Transaction History"));
        showLoading();
    }

    private HistoryGui(DZEconomy plugin, Player player, int page, List<TransactionRecord> records, int totalPages) {
        this.plugin = plugin;
        this.player = player;
        this.page = Math.max(1, page);
        this.totalPages = Math.max(1, totalPages);
        this.inventory = Bukkit.createInventory(this, 54, ColorUtil.translate("&8Transaction History"));
        render(records, totalPages);
    }

    public static HistoryGui create(DZEconomy plugin, Player player, int page,
                                    List<TransactionRecord> records, int totalPages) {
        return new HistoryGui(plugin, player, page, records, totalPages);
    }

    public static void open(DZEconomy plugin, Player player, int page) {
        HistoryGui gui = new HistoryGui(plugin, player, page);
        player.openInventory(gui.getInventory());

        if (plugin.getTransactionManager() == null || !plugin.getTransactionManager().isEnabled()) {
            gui.render(List.of(), 1);
            return;
        }

        int offset = (gui.page - 1) * PAGE_SIZE;
        UUID uuid = player.getUniqueId();
        plugin.getTransactionManager().getHistory(uuid, PAGE_SIZE, offset).thenAccept(records -> {
            plugin.getTransactionManager().getTransactionCount(uuid).thenAccept(count -> {
                int pages = count <= 0 ? 1 : (int) Math.ceil((double) count / PAGE_SIZE);
                FoliaAdapter.runAtEntity(plugin, player, () -> {
                    if (player.isOnline()) {
                        gui.render(records, Math.max(1, pages));
                        player.openInventory(gui.getInventory());
                    }
                });
            });
        });
    }

    private void showLoading() {
        clearRecords();
        ItemStack loading = new ItemStack(Material.CLOCK);
        ItemMeta meta = loading.getItemMeta();
        if (meta != null) {
            meta.setDisplayName(ColorUtil.translate("&7Loading transactions..."));
            loading.setItemMeta(meta);
        }
        inventory.setItem(22, loading);
        populateNav();
    }

    public void render(List<TransactionRecord> records, int totalPages) {
        this.totalPages = Math.max(1, totalPages);
        if (page > this.totalPages) {
            page = this.totalPages;
        }
        clearRecords();
        actions.clear();

        if (records == null || records.isEmpty()) {
            ItemStack empty = new ItemStack(Material.PAPER);
            ItemMeta meta = empty.getItemMeta();
            if (meta != null) {
                meta.setDisplayName(ColorUtil.translate("&7No transactions found"));
                empty.setItemMeta(meta);
            }
            inventory.setItem(22, empty);
        } else {
            int slot = 0;
            for (TransactionRecord record : records) {
                if (slot >= PAGE_SIZE) break;
                inventory.setItem(slot, recordItem(record));
                slot++;
            }
        }
        populateNav();
    }

    private void populateNav() {
        for (int i = 45; i < 54; i++) {
            inventory.setItem(i, null);
            actions.remove(i);
        }
        if (page > 1) {
            inventory.setItem(45, navItem(Material.ARROW, "&ePrevious page"));
            actions.put(45, "prev");
        }
        inventory.setItem(47, navItem(Material.BOOK, "&eBack to wallet"));
        actions.put(47, "wallet");

        inventory.setItem(49, navItem(Material.BARRIER, "&cClose"));
        actions.put(49, "close");

        ItemStack info = navItem(Material.PAPER, "&7Page " + page + " / " + totalPages);
        inventory.setItem(51, info);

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

    private ItemStack recordItem(TransactionRecord record) {
        ItemStack item = new ItemStack(Material.PAPER);
        ItemMeta meta = item.getItemMeta();
        if (meta != null) {
            String amountColor = record.getAmount() >= 0 ? "&a+" : "&c-";
            meta.setDisplayName(ColorUtil.translate("&e" + prettyType(record.getType().name())
                    + " &8| " + amountColor
                    + plugin.getCurrencyManager().formatAmount(record.getCurrency(), Math.abs(record.getAmount()))
                    + " &7" + record.getCurrency().getId()));
            List<String> lore = new ArrayList<>();
            lore.add(ColorUtil.translate("&7Date: &f" + dateFormat().format(new Date(record.getTimestamp()))));
            lore.add(ColorUtil.translate("&7Balance after: &f"
                    + plugin.getCurrencyManager().formatAmount(record.getCurrency(), record.getBalanceAfter())));
            if (record.getCounterparty() != null) {
                lore.add(ColorUtil.translate("&7With: &f" + resolvePlayerName(record.getCounterparty())));
            }
            if (record.getDetail() != null && !record.getDetail().isBlank()) {
                lore.add(ColorUtil.translate("&7" + record.getDetail()));
            }
            meta.setLore(lore);
            item.setItemMeta(meta);
        }
        return item;
    }

    private void clearRecords() {
        for (int i = 0; i < PAGE_SIZE; i++) {
            inventory.setItem(i, null);
        }
        for (int i = 0; i < PAGE_SIZE; i++) {
            actions.remove(i);
        }
    }

    private SimpleDateFormat dateFormat() {
        String pattern = "MM-dd HH:mm";
        try {
            FileConfiguration config = plugin.getConfigManager() != null
                    ? plugin.getConfigManager().getConfig() : null;
            if (config != null) {
                pattern = config.getString("transactions.history-time-format", pattern);
            }
        } catch (Exception ignored) {
        }
        try {
            return new SimpleDateFormat(pattern);
        } catch (IllegalArgumentException e) {
            return new SimpleDateFormat("MM-dd HH:mm");
        }
    }

    private String resolvePlayerName(UUID uuid) {
        String name = Bukkit.getOfflinePlayer(uuid).getName();
        return name != null ? name : "Unknown";
    }

    private String prettyType(String type) {
        String lower = type.toLowerCase(Locale.ROOT).replace('_', ' ');
        return lower.isEmpty() ? lower : Character.toUpperCase(lower.charAt(0)) + lower.substring(1);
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
