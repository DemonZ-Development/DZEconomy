package org.demonz.dev.dzeconomy.command;

import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabExecutor;
import org.bukkit.entity.Player;
import org.demonz.dev.dzeconomy.DZEconomy;
import org.demonz.dev.dzeconomy.gui.WalletGui;
import org.demonz.dev.dzeconomy.util.MessagesUtil;

import java.util.Collections;
import java.util.List;

public class WalletCommand implements TabExecutor {

    private final DZEconomy plugin;

    public WalletCommand(DZEconomy plugin) {
        this.plugin = plugin;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!(sender instanceof Player player)) {
            MessagesUtil.sendMessage(sender, "player-only");
            return true;
        }
        if (!plugin.getConfigManager().getConfig().getBoolean("wallet.enabled", true)) {
            MessagesUtil.sendMessage(sender, "wallet.disabled");
            return true;
        }
        if (!player.hasPermission("dzeconomy.wallet")) {
            MessagesUtil.sendMessage(sender, "no-permission");
            return true;
        }
        WalletGui.open(plugin, player);
        return true;
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        return Collections.emptyList();
    }
}
