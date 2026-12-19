package org.demonz.dev.dzeconomy.manager;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import org.demonz.dev.dzeconomy.DZEconomy;
import org.demonz.dev.dzeconomy.transaction.TransactionRecord;
import org.demonz.dev.dzeconomy.transaction.TransactionType;
import org.demonz.dev.dzeconomy.util.NumberFormatter;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.logging.Level;

public class WebhookManager {

    private final DZEconomy plugin;
    private final ConcurrentLinkedQueue<TransactionRecord> queue = new ConcurrentLinkedQueue<>();
    private final AtomicBoolean draining = new AtomicBoolean(false);
    private final ExecutorService executor = Executors.newSingleThreadExecutor(r -> {
        Thread thread = new Thread(r, "DZEconomy-Webhook");
        thread.setDaemon(true);
        return thread;
    });
    private final HttpClient client = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(10))
            .build();

    private volatile boolean enabled;
    private volatile String url = "";
    private volatile double minAmount;
    private volatile List<String> types = List.of();

    public WebhookManager(DZEconomy plugin) {
        this.plugin = plugin;
        reload();
    }

    public void reload() {
        var config = plugin.getConfigManager().getConfig();
        enabled = config.getBoolean("webhooks.enabled", false);
        url = config.getString("webhooks.url", "");
        minAmount = config.getDouble("webhooks.min-amount", 0.0);
        types = config.getStringList("webhooks.types");
    }

    public boolean isEnabled() {
        return enabled && url != null && !url.isBlank() && !url.contains("YOUR_WEBHOOK");
    }

    public void offer(TransactionRecord record) {
        if (!isEnabled() || record == null) return;
        if (Math.abs(record.getAmount()) < minAmount) return;
        if (!types.isEmpty() && types.stream().noneMatch(type -> type.equalsIgnoreCase(record.getType().name()))) {
            return;
        }
        queue.add(record);
        if (draining.compareAndSet(false, true)) {
            executor.submit(this::drain);
        }
    }

    private void drain() {
        try {
            TransactionRecord record;
            while ((record = queue.poll()) != null) {
                send(record);
                try {
                    Thread.sleep(1000L);
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                    return;
                }
            }
        } finally {
            draining.set(false);
            if (!queue.isEmpty() && draining.compareAndSet(false, true)) {
                executor.submit(this::drain);
            }
        }
    }

    private void send(TransactionRecord record) {
        try {
            JsonObject payload = new JsonObject();
            payload.addProperty("username", plugin.getConfigManager().getConfig()
                    .getString("webhooks.username", "DZEconomy"));
            payload.addProperty("avatar_url", plugin.getConfigManager().getConfig()
                    .getString("webhooks.avatar-url", ""));

            JsonArray embeds = new JsonArray();
            JsonObject embed = new JsonObject();
            embed.addProperty("title", title(record));
            embed.addProperty("description", description(record));
            embed.addProperty("color", color(record.getType()));
            embed.addProperty("timestamp", java.time.Instant.ofEpochMilli(record.getTimestamp()).toString());

            JsonObject footer = new JsonObject();
            footer.addProperty("text", "DZEconomy \u2022 " + record.getCurrency().getId()
                    + " \u2022 " + plugin.getConfigManager().getConfig()
                    .getString("webhooks.server-name", "Minecraft server"));
            embed.add("footer", footer);
            embeds.add(embed);
            payload.add("embeds", embeds);

            URI targetUri;
            try {
                targetUri = URI.create(url.trim());
            } catch (IllegalArgumentException e) {
                plugin.getLogger().warning("Invalid webhook URL configured: " + e.getMessage());
                return;
            }
            if (targetUri.getScheme() == null
                    || (!targetUri.getScheme().equalsIgnoreCase("https")
                    && !targetUri.getScheme().equalsIgnoreCase("http"))) {
                plugin.getLogger().warning("Webhook URL must use http or https scheme.");
                return;
            }

            HttpRequest request = HttpRequest.newBuilder()
                    .uri(targetUri)
                    .timeout(Duration.ofSeconds(15))
                    .header("Content-Type", "application/json")
                    .POST(HttpRequest.BodyPublishers.ofString(payload.toString()))
                    .build();
            HttpResponse<String> response = client.send(request, HttpResponse.BodyHandlers.ofString());
            if (response.statusCode() >= 300) {
                plugin.getLogger().warning("Webhook returned HTTP " + response.statusCode() + ": " + response.body());
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        } catch (Exception e) {
            plugin.getLogger().log(Level.FINE, "Webhook delivery failed", e);
        }
    }

    private String title(TransactionRecord record) {
        return switch (record.getType()) {
            case ADMIN_ADD, ADMIN_REMOVE, ADMIN_SET -> "Admin balance change";
            case TRANSFER -> "Player transfer";
            case TAX -> "Tax collected";
            case PAYOUT -> "Scheduled payout";
            case BANK_DEPOSIT, BANK_WITHDRAW -> "Bank transaction";
            case CONVERT -> "Currency conversion";
            default -> "Economy transaction";
        };
    }

    private String description(TransactionRecord record) {
        String player = plugin.getConfigManager().getConfig().getBoolean("webhooks.show-uuid", false)
                ? record.getPlayer().toString()
                : resolveName(record.getPlayer());
        String amount = (record.getAmount() >= 0 ? "+" : "")
                + NumberFormatter.formatFull(record.getAmount()) + " " + record.getCurrency().getId();
        StringBuilder text = new StringBuilder("**").append(player).append("** `")
                .append(record.getType().name().toLowerCase(Locale.ROOT)).append("` ")
                .append(amount);
        if (record.getCounterparty() != null) {
            text.append(" \u2022 counterparty `").append(resolveName(record.getCounterparty())).append('`');
        }
        text.append("\nBalance after: `").append(NumberFormatter.formatFull(record.getBalanceAfter())).append('`');
        if (record.getDetail() != null && !record.getDetail().isBlank()) {
            text.append("\n").append(record.getDetail());
        }
        return text.toString();
    }

    private String resolveName(java.util.UUID uuid) {
        var data = plugin.getCurrencyManager().getPlayerData(uuid);
        if (data != null && data.getUsername() != null && !data.getUsername().isBlank()) {
            return data.getUsername();
        }
        return uuid.toString().substring(0, 8);
    }

    private int color(TransactionType type) {
        return switch (type) {
            case ADMIN_ADD, ADMIN_REMOVE, ADMIN_SET -> 0xFEE75C;
            case TAX -> 0xED4245;
            case PAYOUT -> 0xEB459E;
            case BANK_DEPOSIT, BANK_WITHDRAW -> 0x5865F2;
            case MOB_REWARD, INTEREST -> 0x57F287;
            default -> 0x3498DB;
        };
    }

    public void shutdown() {
        executor.shutdownNow();
        queue.clear();
    }
}
