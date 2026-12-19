package org.demonz.dev.dzeconomy.sync;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.demonz.dev.dzeconomy.DZEconomy;
import org.demonz.dev.dzeconomy.currency.CurrencyType;
import org.demonz.dev.dzeconomy.event.EconomyTransactionEvent;
import org.demonz.dev.dzeconomy.transaction.TransactionRecord;
import org.demonz.dev.dzeconomy.transaction.TransactionType;
import org.demonz.dev.dzeconomy.util.FoliaAdapter;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;

import java.io.BufferedInputStream;
import java.io.ByteArrayOutputStream;
import java.io.EOFException;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.logging.Level;

public class RedisSyncManager implements Listener {

    private final DZEconomy plugin;
    private final ThreadLocal<Boolean> applyingRemote = ThreadLocal.withInitial(() -> false);
    private final AtomicBoolean running = new AtomicBoolean(false);

    private Thread subscriberThread;
    private Socket subscriberSocket;
    private Socket publisherSocket;
    private final Object publishLock = new Object();

    private String host;
    private int port;
    private String password;
    private String channel;
    private String serverId;

    public RedisSyncManager(DZEconomy plugin) {
        this.plugin = plugin;
    }

    public boolean isEnabled() {
        return plugin.getConfigManager().getConfig().getBoolean("sync.enabled", false)
                && "redis".equalsIgnoreCase(plugin.getConfigManager().getConfig()
                .getString("sync.type", "redis"));
    }

    public void start() {
        if (!isEnabled()) return;
        host = plugin.getConfigManager().getConfig().getString("sync.redis.host", "127.0.0.1");
        port = plugin.getConfigManager().getConfig().getInt("sync.redis.port", 6379);
        password = plugin.getConfigManager().getConfig().getString("sync.redis.password", "");
        channel = plugin.getConfigManager().getConfig().getString("sync.redis.channel", "dzeconomy:sync");
        serverId = plugin.getConfigManager().getConfig().getString("sync.server-id", "server-1");

        if (!running.compareAndSet(false, true)) return;
        subscriberThread = new Thread(this::subscribeLoop, "DZEconomy-Redis-Sub");
        subscriberThread.setDaemon(true);
        subscriberThread.start();
        plugin.getLogger().info("Redis sync enabled on " + host + ":" + port
                + " (channel " + channel + ", server " + serverId + ")");
    }

    public void stop() {
        running.set(false);
        closeQuietly(subscriberSocket);
        closeQuietly(publisherSocket);
        subscriberSocket = null;
        publisherSocket = null;
        if (subscriberThread != null) {
            subscriberThread.interrupt();
            subscriberThread = null;
        }
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onTransaction(EconomyTransactionEvent event) {
        if (!isEnabled() || !plugin.isEnabled()) return;
        if (Boolean.TRUE.equals(applyingRemote.get())) return;
        TransactionRecord record = event.getRecord();
        if (record == null || record.getAmount() == 0) return;
        if (record.getType() == TransactionType.TAX
                || record.getType() == TransactionType.STARTING_BALANCE) {
            return;
        }

        JsonObject payload = new JsonObject();
        payload.addProperty("server", serverId);
        payload.addProperty("type", "tx");
        payload.addProperty("player", record.getPlayer().toString());
        payload.addProperty("currency", record.getCurrency().getId());
        payload.addProperty("amount", record.getAmount());
        payload.addProperty("txType", record.getType().name());
        payload.addProperty("at", record.getTimestamp());
        FoliaAdapter.runTaskAsynchronously(plugin, () -> publish(payload.toString()));
    }

    public void publishBankSync() {
        if (!isEnabled() || !plugin.isEnabled()) return;
        JsonObject payload = new JsonObject();
        payload.addProperty("server", serverId);
        payload.addProperty("type", "bank_sync");
        payload.addProperty("at", System.currentTimeMillis());
        FoliaAdapter.runTaskAsynchronously(plugin, () -> publish(payload.toString()));
    }

    private void publish(String message) {
        try {
            synchronized (publishLock) {
                Socket socket = ensurePublisher();
                writeCommand(socket.getOutputStream(), "PUBLISH", channel, message);
                readReply(socket.getInputStream());
            }
        } catch (Exception e) {
            synchronized (publishLock) {
                closeQuietly(publisherSocket);
                publisherSocket = null;
            }
            plugin.getLogger().log(Level.FINE, "Redis publish failed: " + e.getMessage());
        }
    }

    private Socket ensurePublisher() throws IOException {
        if (publisherSocket != null && !publisherSocket.isClosed() && publisherSocket.isConnected()) {
            return publisherSocket;
        }
        Socket socket = new Socket();
        socket.connect(new InetSocketAddress(host, port), 5000);
        socket.setSoTimeout(5000);
        authenticate(socket);
        publisherSocket = socket;
        return socket;
    }

    private void authenticate(Socket socket) throws IOException {
        if (password == null || password.isBlank()) return;
        writeCommand(socket.getOutputStream(), "AUTH", password);
        Object reply = readReply(socket.getInputStream());
        if (reply instanceof RedisError) {
            throw new IOException("Redis AUTH failed: " + reply);
        }
    }

    private void subscribeLoop() {
        long backoff = 1000L;
        while (running.get()) {
            try {
                Socket socket = new Socket();
                socket.connect(new InetSocketAddress(host, port), 5000);
                socket.setSoTimeout(0);
                authenticate(socket);
                writeCommand(socket.getOutputStream(), "SUBSCRIBE", channel);
                subscriberSocket = socket;
                backoff = 1000L;
                plugin.getLogger().fine("Redis sync subscriber connected.");

                InputStream in = new BufferedInputStream(socket.getInputStream());
                while (running.get()) {
                    Object reply = readReply(in);
                    if (reply instanceof List<?> list && list.size() >= 3
                            && "message".equals(String.valueOf(list.get(0)))) {
                        handleMessage(String.valueOf(list.get(2)));
                    }
                }
            } catch (EOFException e) {
            } catch (Exception e) {
                if (running.get()) {
                    plugin.getLogger().log(Level.FINE,
                            "Redis subscriber disconnected: " + e.getMessage());
                }
            } finally {
                closeQuietly(subscriberSocket);
                subscriberSocket = null;
            }

            if (!running.get()) break;
            try {
                Thread.sleep(backoff);
                backoff = Math.min(backoff * 2, 30_000L);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                break;
            }
        }
    }

    private void handleMessage(String json) {
        try {
            JsonObject payload = JsonParser.parseString(json).getAsJsonObject();
            if (!payload.has("server") || serverId == null || serverId.equals(payload.get("server").getAsString())) return;

            if (payload.has("type") && "bank_sync".equals(payload.get("type").getAsString())) {
                if (plugin.isEnabled() && plugin.getBankManager() != null) {
                    FoliaAdapter.runTaskAsynchronously(plugin, () -> plugin.getBankManager().refreshFromStorage());
                }
                return;
            }

            UUID uuid = UUID.fromString(payload.get("player").getAsString());
            CurrencyType currency = CurrencyType.fromString(payload.get("currency").getAsString());
            if (currency == null) return;
            double amount = payload.get("amount").getAsDouble();
            if (!Double.isFinite(amount) || amount == 0) return;

            if (plugin.getCurrencyManager().getPlayerData(uuid) == null) {
                return;
            }

            if (plugin.isEnabled()) {
                FoliaAdapter.runTask(plugin, () -> applyRemoteDelta(uuid, currency, amount));
            }
        } catch (Exception e) {
            plugin.getLogger().log(Level.FINE, "Ignoring malformed Redis sync payload", e);
        }
    }

    private void applyRemoteDelta(UUID uuid, CurrencyType currency, double amount) {
        if (plugin.getCurrencyManager().getPlayerData(uuid) == null) {
            return;
        }
        applyingRemote.set(true);
        try {
            if (amount > 0) {
                plugin.getCurrencyManager().addBalance(uuid, currency, amount, TransactionType.PLUGIN);
            } else {
                double absolute = Math.abs(amount);
                plugin.getCurrencyManager().removeBalance(uuid, currency, absolute, TransactionType.PLUGIN);
            }
        } finally {
            applyingRemote.set(false);
        }
    }


    private static Object readReply(InputStream in) throws IOException {
        int prefix = in.read();
        if (prefix == -1) throw new EOFException("Redis connection closed");
        String line = readLine(in);
        return switch (prefix) {
            case '+' -> line;
            case '-' -> new RedisError(line);
            case ':' -> Long.parseLong(line);
            case '$' -> {
                int length = Integer.parseInt(line);
                if (length < 0) yield null;
                byte[] data = in.readNBytes(length);
                if (data.length < length) throw new EOFException("Redis connection closed");
                int cr = in.read();
                int lf = in.read();
                if (cr != '\r' || lf != '\n') {
                    throw new IOException("Malformed Redis bulk string terminator");
                }
                yield new String(data, StandardCharsets.UTF_8);
            }
            case '*' -> {
                int count = Integer.parseInt(line);
                if (count < 0) yield null;
                java.util.List<Object> items = new java.util.ArrayList<>(count);
                for (int i = 0; i < count; i++) {
                    items.add(readReply(in));
                }
                yield items;
            }
            default -> null;
        };
    }

    private static String readLine(InputStream in) throws IOException {
        ByteArrayOutputStream buffer = new ByteArrayOutputStream();
        int b;
        while ((b = in.read()) != -1) {
            if (b == '\r') {
                int next = in.read();
                if (next == '\n') break;
                buffer.write(b);
                buffer.write(next);
            } else {
                buffer.write(b);
            }
        }
        if (b == -1) throw new EOFException("Redis connection closed");
        return buffer.toString(StandardCharsets.UTF_8);
    }

    private static void writeCommand(OutputStream out, String... parts) throws IOException {
        StringBuilder builder = new StringBuilder();
        builder.append('*').append(parts.length).append("\r\n");
        for (String part : parts) {
            byte[] bytes = part.getBytes(StandardCharsets.UTF_8);
            builder.append('$').append(bytes.length).append("\r\n").append(part).append("\r\n");
        }
        out.write(builder.toString().getBytes(StandardCharsets.UTF_8));
        out.flush();
    }

    private static void closeQuietly(Socket socket) {
        if (socket == null) return;
        try {
            socket.close();
        } catch (IOException ignored) {
        }
    }

    private record RedisError(String message) {
        @Override
        public String toString() {
            return message;
        }
    }
}
