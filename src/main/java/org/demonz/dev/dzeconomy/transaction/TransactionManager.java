package org.demonz.dev.dzeconomy.transaction;

import org.bukkit.Bukkit;
import org.demonz.dev.dzeconomy.DZEconomy;
import org.demonz.dev.dzeconomy.currency.CurrencyType;
import org.demonz.dev.dzeconomy.event.EconomyTransactionEvent;
import org.demonz.dev.dzeconomy.util.FoliaAdapter;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.logging.Level;

public class TransactionManager {

    private final DZEconomy plugin;
    private final ConcurrentLinkedQueue<TransactionRecord> pending = new ConcurrentLinkedQueue<>();
    private final AtomicBoolean flushing = new AtomicBoolean(false);
    private FoliaAdapter.FoliaTask flushTask;
    private FoliaAdapter.FoliaTask retentionTask;
    private volatile boolean enabled;

    public TransactionManager(DZEconomy plugin) {
        this.plugin = plugin;
        this.enabled = plugin.getConfigManager().getConfig().getBoolean("transactions.enabled", true);
    }

    public void start() {
        long interval = Math.max(20L, plugin.getConfigManager().getConfig()
                .getLong("transactions.flush-interval-seconds", 5) * 20L);
        flushTask = FoliaAdapter.runTaskTimerAsynchronously(plugin, this::flush, interval, interval);

        int retentionDays = plugin.getConfigManager().getConfig()
                .getInt("transactions.retention-days", 0);
        if (retentionDays > 0) {
            long ticks = 20L * 60L * 60L * 6L;
            retentionTask = FoliaAdapter.runTaskTimerAsynchronously(plugin, () -> {
                long cutoff = System.currentTimeMillis() - (retentionDays * 24L * 60L * 60L * 1000L);
                purge(cutoff).thenAccept(removed -> {
                    if (removed > 0) {
                        plugin.getLogger().info("Purged " + removed
                                + " transaction(s) older than " + retentionDays + " day(s).");
                    }
                });
            }, ticks, ticks);
        }
    }

    public boolean isEnabled() {
        return enabled;
    }

    public void setEnabled(boolean enabled) {
        this.enabled = enabled;
    }

    public void record(TransactionRecord record) {
        if (record == null) return;

        try {
            Bukkit.getPluginManager().callEvent(new EconomyTransactionEvent(record));
        } catch (Exception e) {
            plugin.getLogger().log(Level.WARNING, "A plugin threw while handling a transaction event", e);
        }

        if (enabled) {
            pending.add(record);
            if (pending.size() >= Math.max(10, plugin.getConfigManager().getConfig()
                    .getInt("transactions.batch-size", 100))) {
                FoliaAdapter.runTaskAsynchronously(plugin, this::flush);
            }
        }

        if (plugin.getWebhookManager() != null) {
            plugin.getWebhookManager().offer(record);
        }
    }

    public void flush() {
        if (!flushing.compareAndSet(false, true)) return;
        try {
            List<TransactionRecord> batch = new ArrayList<>();
            TransactionRecord record;
            while ((record = pending.poll()) != null) {
                batch.add(record);
                if (batch.size() >= 500) {
                    write(batch);
                    batch.clear();
                }
            }
            if (!batch.isEmpty()) {
                write(batch);
            }
        } finally {
            flushing.set(false);
        }
    }

    private void write(Collection<TransactionRecord> batch) {
        try {
            plugin.getStorageProvider().logTransactions(batch);
        } catch (Exception e) {
            plugin.getLogger().log(Level.SEVERE, "Failed to persist " + batch.size() + " transaction(s)", e);
        }
    }

    public void shutdown() {
        if (flushTask != null) {
            flushTask.cancel();
            flushTask = null;
        }
        if (retentionTask != null) {
            retentionTask.cancel();
            retentionTask = null;
        }
        long deadline = System.currentTimeMillis() + 5000L;
        while (flushing.get() && System.currentTimeMillis() < deadline) {
            try {
                Thread.sleep(10L);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                break;
            }
        }
        flush();
    }

    public CompletableFuture<List<TransactionRecord>> getHistory(UUID player, int limit, int offset) {
        return CompletableFuture.supplyAsync(() -> {
            try {
                return plugin.getStorageProvider().getTransactions(player, limit, offset);
            } catch (Exception e) {
                plugin.getLogger().log(Level.WARNING, "Failed to read transaction history for " + player, e);
                return List.of();
            }
        });
    }

    public CompletableFuture<List<TransactionRecord>> getRecent(int limit) {
        return CompletableFuture.supplyAsync(() -> {
            try {
                return plugin.getStorageProvider().getRecentTransactions(limit);
            } catch (Exception e) {
                plugin.getLogger().log(Level.WARNING, "Failed to read recent transactions", e);
                return List.of();
            }
        });
    }

    public CompletableFuture<Long> getTransactionCount(UUID player) {
        return CompletableFuture.supplyAsync(() -> {
            try {
                return plugin.getStorageProvider().getTransactionCount(player);
            } catch (Exception e) {
                return 0L;
            }
        });
    }

    public CompletableFuture<Double> getTaxCollected(CurrencyType currency) {
        return CompletableFuture.supplyAsync(() -> {
            try {
                return plugin.getStorageProvider().getTaxCollected(currency.getId());
            } catch (Exception e) {
                return 0.0;
            }
        });
    }

    public CompletableFuture<Integer> purge(long beforeTimestamp) {
        return CompletableFuture.supplyAsync(() -> {
            try {
                int removed = plugin.getStorageProvider().purgeTransactions(beforeTimestamp);
                if (plugin.getLeaderboardManager() != null) {
                    plugin.getLeaderboardManager().invalidate();
                }
                return removed;
            } catch (Exception e) {
                plugin.getLogger().log(Level.WARNING, "Failed to purge transactions", e);
                return -1;
            }
        });
    }
}
