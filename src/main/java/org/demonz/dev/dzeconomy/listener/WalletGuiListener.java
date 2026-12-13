package org.demonz.dev.dzeconomy.listener;

import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.demonz.dev.dzeconomy.DZEconomy;
import org.demonz.dev.dzeconomy.gui.WalletGui;

public class WalletGuiListener implements Listener {

    private final DZEconomy plugin;

    public WalletGuiListener(DZEconomy plugin) {
        this.plugin = plugin;
    }

    @EventHandler
    public void onClick(InventoryClickEvent event) {
        if (!(event.getInventory().getHolder() instanceof WalletGui wallet)) {
            return;
        }
        event.setCancelled(true);
        if (!(event.getWhoClicked() instanceof Player player)) {
            return;
        }

        String action = wallet.actionAt(event.getRawSlot());
        if (action == null) return;

        switch (action) {
            case "close" -> player.closeInventory();
            case "history" -> {
                player.closeInventory();
                player.performCommand("money history");
            }
            case "bank" -> {
                player.closeInventory();
                player.performCommand("bank list");
            }
            default -> {
            }
        }
    }
}
