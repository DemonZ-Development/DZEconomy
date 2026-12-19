package org.demonz.dev.dzeconomy.task;

import org.demonz.dev.dzeconomy.DZEconomy;
import org.demonz.dev.dzeconomy.currency.CurrencyManager;
import org.demonz.dev.dzeconomy.data.PlayerData;

import java.util.HashSet;
import java.util.Set;
import java.util.UUID;

public class AutoSaveTask implements Runnable {

    private final DZEconomy plugin;

    public AutoSaveTask(DZEconomy plugin) {
        this.plugin = plugin;
    }

    @Override
    public void run() {
        CurrencyManager cm = plugin.getCurrencyManager();
        Set<UUID> cachedPlayers = new HashSet<>(cm.getCachedPlayerUUIDs());

        if (cachedPlayers.isEmpty()) {
            return;
        }

        long startTime = System.currentTimeMillis();
        int savedCount = 0;
        int failedCount = 0;

        for (UUID uuid : cachedPlayers) {
            try {
                PlayerData data = cm.getPlayerData(uuid); 
                if (data != null) {
                    boolean saved = true;
                    if (data.isDirty()) {
                        saved = cm.savePlayerDataWithResult(uuid);
                        if (saved) {
                            savedCount++;
                        } else {
                            failedCount++;
                        }
                    }
                    if (saved && !cm.isPlayerOnline(uuid)) {
                        cm.unloadPlayerData(uuid);
                    }
                }
            } catch (Exception e) {
                failedCount++;
                
                plugin.getLogger().warning("[AutoSave] Failed to save data for player " + uuid + ": " + e.getMessage());
            }
        }

        long elapsed = System.currentTimeMillis() - startTime;

        if (savedCount > 0 || failedCount > 0) {
            plugin.getLogger().info("[AutoSave] " + savedCount + " saved, " + failedCount + " failed (" + elapsed + "ms)");
        }
    }
}
