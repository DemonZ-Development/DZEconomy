package org.demonz.dev.dzeconomy.manager;

import org.demonz.dev.dzeconomy.DZEconomy;
import org.demonz.dev.dzeconomy.data.PlayerData;
import org.demonz.dev.dzeconomy.storage.StorageProvider;
import org.demonz.dev.dzeconomy.storage.StorageType;
import org.demonz.dev.dzeconomy.storage.impl.*;
import org.demonz.dev.dzeconomy.util.ColorUtil;
import org.demonz.dev.dzeconomy.util.FoliaAdapter;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.bukkit.Bukkit;
import org.bukkit.command.CommandSender;

import java.io.*;
import java.nio.file.*;
import java.text.SimpleDateFormat;
import java.util.*;
import java.util.logging.Level;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

public class MigrationManager {
    
    private final DZEconomy plugin;
    
    private static final Set<String> VALID_TYPES = new HashSet<>(Arrays.asList(
        "flatfile", "yaml", "sqlite", "mysql"
    ));
    
    public MigrationManager(DZEconomy plugin) {
        this.plugin = plugin;
    }
    
    private boolean validateMigrationType(String type) {
        if (type == null) return false;
        return VALID_TYPES.contains(type.toLowerCase());
    }
    
    public boolean createBackup() {
        flushLiveState();
        String timestamp = new SimpleDateFormat("yyyy-MM-dd_HH-mm-ss").format(new Date());
        Path backupDir = plugin.getDataFolder().toPath().resolve("backups");
        
        try {
            Files.createDirectories(backupDir);
            Path backupFile = backupDir.resolve("backup_" + timestamp + ".zip");

            try {
                Path snapshot = createDataSnapshot();
                plugin.getLogger().info("Economy snapshot created: " + snapshot.getFileName());
            } catch (Exception e) {
                plugin.getLogger().warning("Could not create portable economy snapshot: " + e.getMessage());
            }

            if (plugin.getStorageProvider() != null) {
                plugin.getStorageProvider().checkpoint();
            }
            
            try (ZipOutputStream zos = new ZipOutputStream(Files.newOutputStream(backupFile))) {
                Path dataFolder = plugin.getDataFolder().toPath();
                backupDirectory(dataFolder, dataFolder, zos);
            }
            
            plugin.getLogger().info("Backup created: " + backupFile.getFileName());
            return true;
        } catch (IOException e) {
            plugin.getLogger().severe("Failed to create backup: " + e.getMessage());
            return false;
        }
    }

    private void flushLiveState() {
        if (plugin.getCurrencyManager() != null) {
            plugin.getCurrencyManager().saveAllPlayersSync();
        }
        if (plugin.getTransactionManager() != null) {
            plugin.getTransactionManager().flush();
        }
    }
    
    private void backupDirectory(Path root, Path current, ZipOutputStream zos) throws IOException {
        try (DirectoryStream<Path> stream = Files.newDirectoryStream(current)) {
            for (Path path : stream) {
                if (Files.isDirectory(path)) {
                    
                    if (path.getFileName().toString().equals("backups")) continue;
                    backupDirectory(root, path, zos);
                } else {
                    String entryName = root.relativize(path).toString().replace('\\', '/');
                    zos.putNextEntry(new ZipEntry(entryName));
                    Files.copy(path, zos);
                    zos.closeEntry();
                }
            }
        }
    }
    
    public Path createDataSnapshot() throws IOException {
        flushLiveState();
        String timestamp = new SimpleDateFormat("yyyy-MM-dd_HH-mm-ss").format(new Date());
        Path backupDir = plugin.getDataFolder().toPath().resolve("backups");
        Files.createDirectories(backupDir);
        Path target = backupDir.resolve("economy_" + timestamp + ".json");

        JsonObject root = new JsonObject();
        root.addProperty("format", 1);
        root.addProperty("created-at", System.currentTimeMillis());
        root.addProperty("server", Bukkit.getName());

        JsonArray players = new JsonArray();
        StorageProvider storage = plugin.getStorageProvider();
        Set<UUID> allUuids = new LinkedHashSet<>();
        if (storage != null) {
            allUuids.addAll(storage.getAllPlayerUUIDs());
        }
        if (plugin.getCurrencyManager() != null) {
            allUuids.addAll(plugin.getCurrencyManager().getCachedPlayerUUIDs());
        }
        for (UUID uuid : allUuids) {
            PlayerData data = plugin.getCurrencyManager() != null
                    ? plugin.getCurrencyManager().getPlayerData(uuid)
                    : null;
            if (data == null && storage != null) {
                data = storage.loadPlayerData(uuid);
            }
            if (data == null) continue;
            JsonObject entry = new JsonObject();
            entry.addProperty("uuid", uuid.toString());
            entry.addProperty("name", data.getUsername());
            JsonObject balances = new JsonObject();
            for (org.demonz.dev.dzeconomy.currency.CurrencyType type
                    : org.demonz.dev.dzeconomy.currency.CurrencyType.values()) {
                balances.addProperty(type.getId(), data.getBalance(type));
            }
            entry.add("balances", balances);
            players.add(entry);
        }
        root.add("players", players);

        JsonArray banks = new JsonArray();
        if (plugin.getBankManager() != null) {
            for (org.demonz.dev.dzeconomy.bank.Bank bank : plugin.getBankManager().getBanks()) {
                JsonObject entry = new JsonObject();
                entry.addProperty("name", bank.getName());
                entry.addProperty("owner", bank.getOwner().toString());
                entry.addProperty("balance", bank.getBalance());
                entry.addProperty("created-at", bank.getCreatedAt());
                JsonArray members = new JsonArray();
                for (UUID member : bank.getMembers()) {
                    members.add(member.toString());
                }
                entry.add("members", members);
                banks.add(entry);
            }
        }
        root.add("banks", banks);

        Files.writeString(target, root.toString(), java.nio.charset.StandardCharsets.UTF_8);
        return target;
    }

    public List<String> listSnapshots() {
        Path backupDir = plugin.getDataFolder().toPath().resolve("backups");
        if (!Files.isDirectory(backupDir)) return Collections.emptyList();
        List<String> names = new ArrayList<>();
        try (DirectoryStream<Path> stream = Files.newDirectoryStream(backupDir, "economy_*.json")) {
            for (Path path : stream) {
                names.add(path.getFileName().toString());
            }
        } catch (IOException ignored) {
        }
        Collections.sort(names, Collections.reverseOrder());
        return names;
    }

    public boolean restoreSnapshot(String fileName, CommandSender sender) {
        if (fileName == null || fileName.isBlank()) {
            sendMessageSafe(sender, "&cUsage: /economy restore <snapshot-file>");
            return false;
        }
        String safeName = Paths.get(fileName).getFileName().toString();
        if (!safeName.startsWith("economy_") || !safeName.endsWith(".json")) {
            sendMessageSafe(sender, "&cInvalid snapshot name. Use a file listed by /economy restore list.");
            return false;
        }
        Path file = plugin.getDataFolder().toPath().resolve("backups").resolve(safeName);
        if (!Files.isRegularFile(file)) {
            sendMessageSafe(sender, "&cSnapshot not found: " + safeName);
            return false;
        }

        try {
            JsonObject root = JsonParser.parseString(Files.readString(file)).getAsJsonObject();
            JsonArray players = root.getAsJsonArray("players");
            if (players == null) {
                sendMessageSafe(sender, "&cSnapshot has no player data.");
                return false;
            }

            sendMessageSafe(sender, "&7Creating a safety snapshot before restoring...");
            try {
                createDataSnapshot();
            } catch (IOException e) {
                sendMessageSafe(sender, "&cCould not create safety snapshot; restore aborted.");
                return false;
            }

            int restored = 0;
            int skipped = 0;
            for (com.google.gson.JsonElement element : players) {
                try {
                    JsonObject entry = element.getAsJsonObject();
                    UUID uuid = UUID.fromString(entry.get("uuid").getAsString());
                    JsonObject balances = entry.getAsJsonObject("balances");
                    if (balances == null) {
                        skipped++;
                        continue;
                    }
                    for (org.demonz.dev.dzeconomy.currency.CurrencyType type
                            : org.demonz.dev.dzeconomy.currency.CurrencyType.values()) {
                        if (!balances.has(type.getId())) continue;
                        double amount = balances.get(type.getId()).getAsDouble();
                        if (!Double.isFinite(amount) || amount < 0) continue;
                        plugin.getCurrencyManager().setBalance(uuid, type, amount,
                                org.demonz.dev.dzeconomy.transaction.TransactionType.ADMIN_SET);
                    }
                    if (Bukkit.getPlayer(uuid) == null) {
                        plugin.getCurrencyManager().unloadPlayerData(uuid);
                    }
                    restored++;
                } catch (Exception e) {
                    skipped++;
                    plugin.getLogger().warning("Skipped invalid snapshot entry: " + e.getMessage());
                }
            }
            int restoredBanks = 0;
            if (root.has("banks") && root.get("banks").isJsonArray() && plugin.getBankManager() != null) {
                List<org.demonz.dev.dzeconomy.bank.Bank> parsedBanks = new ArrayList<>();
                for (com.google.gson.JsonElement element : root.getAsJsonArray("banks")) {
                    try {
                        JsonObject entry = element.getAsJsonObject();
                        String name = entry.get("name").getAsString();
                        UUID owner = UUID.fromString(entry.get("owner").getAsString());
                        double balance = entry.has("balance") ? entry.get("balance").getAsDouble() : 0.0;
                        if (!Double.isFinite(balance) || balance < 0.0) {
                            skipped++;
                            plugin.getLogger().warning("Skipped bank snapshot entry with invalid balance: " + name);
                            continue;
                        }
                        long created = entry.has("created-at") ? entry.get("created-at").getAsLong()
                                : System.currentTimeMillis();
                        Set<UUID> members = new LinkedHashSet<>();
                        if (entry.has("members") && entry.get("members").isJsonArray()) {
                            for (com.google.gson.JsonElement member : entry.getAsJsonArray("members")) {
                                try {
                                    members.add(UUID.fromString(member.getAsString()));
                                } catch (Exception ignored) {
                                }
                            }
                        }
                        parsedBanks.add(new org.demonz.dev.dzeconomy.bank.Bank(name, owner, balance, created, members));
                    } catch (Exception e) {
                        skipped++;
                        plugin.getLogger().warning("Skipped invalid bank snapshot entry: " + e.getMessage());
                    }
                }
                plugin.getBankManager().replaceAllBanks(parsedBanks);
                restoredBanks = parsedBanks.size();
            }
            if (plugin.getLeaderboardManager() != null) {
                plugin.getLeaderboardManager().invalidate();
            }
            sendMessageSafe(sender, "&aRestore complete: &e" + restored + " &aplayer(s) restored, &e"
                    + restoredBanks + " &abank(s), &e" + skipped + " &cskipped.");
            return skipped == 0;
        } catch (Exception e) {
            plugin.getLogger().log(Level.SEVERE, "Snapshot restore failed", e);
            sendMessageSafe(sender, "&cRestore failed: " + e.getMessage());
            return false;
        }
    }

    public static String normalizeStorageType(String type) {
        if (type == null) return "";
        String lower = type.trim().toLowerCase(Locale.ROOT);
        return "yaml".equals(lower) ? "flatfile" : lower;
    }

    public boolean migrate(String fromType, String toType, CommandSender sender) {        
        if (!validateMigrationType(fromType)) {
            sendMessageSafe(sender, "&cInvalid source storage type: " + fromType + ". Valid types: " + VALID_TYPES);
            return false;
        }
        if (!validateMigrationType(toType)) {
            sendMessageSafe(sender, "&cInvalid target storage type: " + toType + ". Valid types: " + VALID_TYPES);
            return false;
        }
        
        String normalizedFrom = normalizeStorageType(fromType);
        String normalizedTo = normalizeStorageType(toType);
        if (normalizedFrom.equals(normalizedTo)) {
            sendMessageSafe(sender, "&cSource and target storage types are the same!");
            return false;
        }
        
        sendMessageSafe(sender, "&aStarting migration from &e" + fromType + " &ato &e" + toType + "&a...");

        flushLiveState();
        
        sendMessageSafe(sender, "&7Creating backup...");
        if (!createBackup()) {
            sendMessageSafe(sender, "&cBackup failed! Migration aborted for safety.");
            return false;
        }
        sendMessageSafe(sender, "&aBackup created successfully.");
        
        StorageProvider sourceProvider = null;
        StorageProvider targetProvider = null;
        
        try {
            
            sourceProvider = createStorageProvider(normalizedFrom);
            if (sourceProvider == null) {
                sendMessageSafe(sender, "&cFailed to create source storage provider: " + fromType);
                return false;
            }
            
            targetProvider = createStorageProvider(normalizedTo);
            if (targetProvider == null) {
                sendMessageSafe(sender, "&cFailed to create target storage provider: " + toType);
                return false;
            }
            
            if (!sourceProvider.initialize()) {
                sendMessageSafe(sender, "&cFailed to initialize source storage provider: " + fromType);
                return false;
            }
            if (!targetProvider.initialize()) {
                sendMessageSafe(sender, "&cFailed to initialize target storage provider: " + toType);
                return false;
            }
            
            boolean banksOk = true;
            List<org.demonz.dev.dzeconomy.bank.Bank> sourceBanks = sourceProvider.loadBanks();
            if (sourceBanks != null && !sourceBanks.isEmpty()) {
                banksOk = targetProvider.saveBanks(sourceBanks);
                if (banksOk) {
                    sendMessageSafe(sender, "&aMigrated &e" + sourceBanks.size() + " &abank account(s).");
                } else {
                    sendMessageSafe(sender, "&cFailed to migrate bank accounts. Check console for details.");
                    plugin.getLogger().warning("Bank migration to " + toType + " failed");
                }
            }

            boolean ledgerOk = true;
            try {
                List<org.demonz.dev.dzeconomy.transaction.TransactionRecord> ledger =
                        sourceProvider.getRecentTransactions(100_000);
                if (ledger != null && !ledger.isEmpty()) {
                    List<org.demonz.dev.dzeconomy.transaction.TransactionRecord> ordered =
                            new ArrayList<>(ledger);
                    Collections.reverse(ordered);
                    int batchSize = 500;
                    for (int i = 0; i < ordered.size(); i += batchSize) {
                        int end = Math.min(ordered.size(), i + batchSize);
                        targetProvider.logTransactions(ordered.subList(i, end));
                    }
                    sendMessageSafe(sender, "&aMigrated &e" + ordered.size() + " &atransaction record(s).");
                }
            } catch (Exception e) {
                ledgerOk = false;
                plugin.getLogger().warning("Transaction ledger migration failed: " + e.getMessage());
                sendMessageSafe(sender, "&cFailed to migrate transaction ledger. Check console for details.");
            }

            sendMessageSafe(sender, "&7Querying all player data from source...");
            Set<UUID> allUUIDs = new HashSet<>(sourceProvider.getAllPlayerUUIDs());

            if (allUUIDs.isEmpty()) {
                sendMessageSafe(sender, "&eNo player data found to migrate.");
                return banksOk && ledgerOk;
            }
            
            sendMessageSafe(sender, "&aFound &e" + allUUIDs.size() + " &aplayers to migrate.");
            
            int migrated = 0;
            int failed = 0;
            
            for (UUID uuid : allUUIDs) {
                try {
                    
                    org.demonz.dev.dzeconomy.data.PlayerData data = sourceProvider.loadPlayerData(uuid);
                    if (data != null) {
                        data.setDirty(true); 
                        if (targetProvider.savePlayerData(data)) {
                            migrated++;
                        } else {
                            failed++;
                            plugin.getLogger().warning("Failed to save player " + uuid + " to target storage");
                        }
                    } else {
                        failed++;
                        plugin.getLogger().warning("Failed to load player " + uuid + " from source storage");
                    }
                    
                    if (migrated > 0 && migrated % 50 == 0) {
                        sendMessageSafe(sender, "&7Migrated &e" + migrated + "&7/" + allUUIDs.size() + " players...");
                    }
                } catch (Exception e) {
                    failed++;
                    plugin.getLogger().warning("Failed to migrate player " + uuid + ": " + e.getMessage());
                }
            }
            
            sendMessageSafe(sender, "&aMigration complete! &e" + migrated + " &aplayers migrated, &e" + failed + " &cfailed.");
            
            if (failed == 0 && banksOk && ledgerOk) {
                sendMessageSafe(sender, "&aYou can now update storage.type in config.yml to &e" + normalizedTo + "&a and restart.");
            } else {
                sendMessageSafe(sender, "&eSome data failed to migrate. Check console for details.");
            }

            return failed == 0 && banksOk && ledgerOk;
            
        } catch (Exception e) {
            sendMessageSafe(sender, "&cMigration failed with error: " + e.getMessage());
            plugin.getLogger().log(Level.SEVERE, "Migration failed: " + e.getMessage(), e);
            return false;
        } finally {
            
            if (sourceProvider != null) {
                try {
                    sourceProvider.shutdown();
                } catch (Exception e) {
                    plugin.getLogger().warning("Error closing source provider: " + e.getMessage());
                }
            }
            if (targetProvider != null) {
                try {
                    targetProvider.shutdown();
                } catch (Exception e) {
                    plugin.getLogger().warning("Error closing target provider: " + e.getMessage());
                }
            }
        }
    }
    
    private StorageProvider createStorageProvider(String type) {
        try {
            String normalized = type.toUpperCase();
            if (normalized.equals("YAML")) normalized = "FLATFILE";
            StorageType storageType = StorageType.valueOf(normalized);
            return plugin.createStorageProvider(storageType);
        } catch (IllegalArgumentException e) {
            plugin.getLogger().severe("Unknown storage type: " + type);
            return null;
        }
    }
    
    private void sendMessageSafe(CommandSender sender, String message) {
        if (sender == null) return;
        String translated = org.demonz.dev.dzeconomy.util.ColorUtil.translate(message);
        if (Bukkit.isPrimaryThread()) {
            sender.sendMessage(translated);
        } else {
            FoliaAdapter.runTask(plugin, () -> sender.sendMessage(translated));
        }
    }
}
