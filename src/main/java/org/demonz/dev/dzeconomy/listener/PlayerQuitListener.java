package org.demonz.dev.dzeconomy.listener;

import org.demonz.dev.dzeconomy.DZEconomy;
import org.demonz.dev.dzeconomy.currency.CurrencyManager;
import org.demonz.dev.dzeconomy.data.CurrencyRequest;
import org.demonz.dev.dzeconomy.currency.CurrencyType;
import org.demonz.dev.dzeconomy.data.PlayerData;
import org.demonz.dev.dzeconomy.util.MessagesUtil;

import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerQuitEvent;

import java.util.UUID;

public class PlayerQuitListener implements Listener {

    private final DZEconomy plugin;

    public PlayerQuitListener(DZEconomy plugin) {
        this.plugin = plugin;
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onPlayerQuit(PlayerQuitEvent event) {
        Player player = event.getPlayer();
        UUID uuid = player.getUniqueId();
        CurrencyManager cm = plugin.getCurrencyManager();

        cm.setPlayerOnline(uuid, false);

        PlayerData data = cm.getPlayerData(uuid);
        if (data != null) {
            data.setLastSeen(System.currentTimeMillis());
        }

        cm.removeCombatTag(uuid);
        if (plugin.getInterestTask() != null) {
            plugin.getInterestTask().removePlayer(uuid);
        }
        if (plugin.getEntityDeathListener() != null) {
            plugin.getEntityDeathListener().removePlayer(uuid);
        }
        plugin.getRankManager().removePlayerRank(uuid);
        if (plugin.getLuckPermsIntegration() != null) {
            plugin.getLuckPermsIntegration().removePlayer(uuid);
        }
        if (plugin.getPlaceholderExpansion() != null) {
            plugin.getPlaceholderExpansion().removePlayerCache(uuid);
        }

        java.util.List<CurrencyRequest> requestsFrom = cm.getRequestsFrom(uuid);
        for (CurrencyRequest request : requestsFrom) {
            cm.removeRequest(request.getRequestedPlayer(), request);
            Player targetPlayer = plugin.getServer().getPlayer(request.getRequestedPlayer());
            if (targetPlayer != null && targetPlayer.isOnline()) {
                org.demonz.dev.dzeconomy.util.FoliaAdapter.runAtEntity(plugin, targetPlayer, () ->
                        MessagesUtil.sendMessage(targetPlayer, "request-cancelled-quit",
                                "%player%", player.getName(),
                                "%currency%", request.getCurrencyType().name().toLowerCase()));
            }
        }

        java.util.List<CurrencyRequest> requestsTo = cm.getRequestsTo(uuid);
        for (CurrencyRequest request : requestsTo) {
            cm.removeRequest(request.getRequestedPlayer(), request);
            Player requester = plugin.getServer().getPlayer(request.getRequester());
            if (requester != null && requester.isOnline()) {
                org.demonz.dev.dzeconomy.util.FoliaAdapter.runAtEntity(plugin, requester, () ->
                        MessagesUtil.sendMessage(requester, "request-cancelled-quit",
                                "%player%", player.getName(),
                                "%currency%", request.getCurrencyType().name().toLowerCase()));
            }
        }

        org.demonz.dev.dzeconomy.util.FoliaAdapter.runTaskAsynchronously(plugin, () -> cm.unloadPlayerData(uuid));
    }
}
