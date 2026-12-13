package org.demonz.dev.dzeconomy.gui;

import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.OfflinePlayer;
import org.bukkit.entity.Player;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.demonz.dev.dzeconomy.DZEconomy;
import org.demonz.dev.dzeconomy.currency.CurrencyType;
import org.demonz.dev.dzeconomy.util.ColorUtil;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

public class TransferConfirmGui implements InventoryHolder {

    private final DZEconomy plugin;
    private final UUID senderUuid;
    private final UUID targetUuid;
    private final String targetName;
    private final double amount;
    private final CurrencyType currencyType;
    private final Inventory inventory;
    private final Map<Integer, String> actions = new HashMap<>();

    private TransferConfirmGui(DZEconomy plugin, Player sender, OfflinePlayer target,
                               String targetName, double amount, CurrencyType currencyType) {
        this.plugin = plugin;
        this.senderUuid = sender.getUniqueId();
        this.targetUuid = target.getUniqueId();
        this.targetName = targetName;
        this.amount = amount;
        this.currencyType = currencyType;
        this.inventory = Bukkit.createInventory(this, 27, ColorUtil.translate("&cConfirm Transfer"));
        populate(sender);
    }

    public static TransferConfirmGui create(DZEconomy plugin, Player sender, OfflinePlayer target,
                                            String targetName, double amount, CurrencyType currencyType) {
        return new TransferConfirmGui(plugin, sender, target, targetName, amount, currencyType);
    }

    public static void open(DZEconomy plugin, Player sender, OfflinePlayer target,
                            String targetName, double amount, CurrencyType currencyType) {
        sender.openInventory(new TransferConfirmGui(plugin, sender, target, targetName, amount, currencyType)
                .getInventory());
    }

    private void populate(Player sender) {
        String displayName = targetName != null ? targetName : "Unknown";
        ItemStack summary = new ItemStack(Material.PAPER);
        ItemMeta meta = summary.getItemMeta();
        if (meta != null) {
            meta.setDisplayName(ColorUtil.translate("&eConfirm this transfer"));
            List<String> lore = new java.util.ArrayList<>();
            lore.add(ColorUtil.translate("&7To: &f" + displayName));
            lore.add(ColorUtil.translate("&7Amount: &a"
                    + plugin.getCurrencyManager().formatAmount(currencyType, amount)
                    + " &7" + currencyType.getId()));
            double balance = plugin.getCurrencyManager().getBalance(senderUuid, currencyType);
            lore.add(ColorUtil.translate("&7Your balance: &f"
                    + plugin.getCurrencyManager().formatAmount(currencyType, balance)));
            lore.add(ColorUtil.translate("&cThis action cannot be undone."));
            meta.setLore(lore);
            summary.setItemMeta(meta);
        }
        inventory.setItem(13, summary);

        inventory.setItem(11, button(Material.LIME_STAINED_GLASS_PANE, "&aConfirm"));
        actions.put(11, "confirm");
        inventory.setItem(15, button(Material.RED_STAINED_GLASS_PANE, "&cCancel"));
        actions.put(15, "cancel");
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

    public UUID getSenderUuid() {
        return senderUuid;
    }

    public UUID getTargetUuid() {
        return targetUuid;
    }

    public String getTargetName() {
        return targetName;
    }

    public double getAmount() {
        return amount;
    }

    public CurrencyType getCurrencyType() {
        return currencyType;
    }

    public String actionAt(int slot) {
        return actions.get(slot);
    }

    @Override
    public Inventory getInventory() {
        return inventory;
    }
}
