package org.demonz.dev.dzeconomy.update;

import org.demonz.dev.dzeconomy.DZEconomy;
import org.demonz.dev.dzeconomy.adapter.FeatureAdapter;
import org.demonz.dev.dzeconomy.util.ColorUtil;
import org.demonz.dev.dzeconomy.util.FoliaAdapter;
import org.demonz.dev.dzeconomy.util.MinecraftVersion;
import org.bukkit.Bukkit;
import org.bukkit.command.ConsoleCommandSender;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.CompletableFuture;
import java.util.logging.Level;

public class UpdateManager {

    private final DZEconomy plugin;
    private volatile ModrinthAPIClient modrinthClient;
    private volatile DemonZAPIClient demonZClient;
    private volatile UpdateCandidate latestCandidate;
    private volatile boolean updateAvailable = false;

    public UpdateManager(DZEconomy plugin) {
        this.plugin = plugin;
        reload();
    }

    public void reload() {
        FileConfiguration config = plugin.getConfigManager().getConfig();
        String version = plugin.getDescription().getVersion();
        String projectId = config.getString("updates.modrinth-project-id", "dzeconomy");
        String slug = config.getString("updates.demonz-project-slug", "dzeconomy");
        this.modrinthClient = new ModrinthAPIClient(projectId, version);
        this.demonZClient = new DemonZAPIClient(slug, version);
    }

    public CompletableFuture<Boolean> checkForUpdates() {
        return CompletableFuture.supplyAsync(() -> {
            List<UpdateCandidate> candidates = gatherCandidates();
            String currentVersion = plugin.getDescription().getVersion();
            latestCandidate = UpdateCandidate.selectLatest(currentVersion, candidates);
            updateAvailable = latestCandidate != null;
            return updateAvailable;
        }).thenApplyAsync(available -> {
            if (available && plugin.isEnabled()) {
                FoliaAdapter.runTask(plugin, this::notifyAdmins);
            }
            return available;
        });
    }

    private List<UpdateCandidate> gatherCandidates() {
        FileConfiguration config = plugin.getConfigManager().getConfig();
        String source = config.getString("updates.source", "auto");
        String normalizedSource = source == null ? "auto" : source.trim().toLowerCase(Locale.ROOT);
        String channel = config.getString("updates.channel", "stable");
        String currentVersion = plugin.getDescription().getVersion();
        String platform = detectPlatform();
        String mcVersion = detectMinecraftVersion();

        List<UpdateCandidate> candidates = new ArrayList<>();

        if (normalizedSource.equals("auto") || normalizedSource.equals("demonz")) {
            try {
                UpdateCandidate candidate = demonZClient.fetchLatest(currentVersion, platform, mcVersion, channel);
                if (candidate != null && UpdateCandidate.channelAllows(channel, candidate.getVersionType())) {
                    candidates.add(candidate);
                }
            } catch (Exception e) {
                if (plugin.isEnabled()) {
                    plugin.getLogger().log(Level.WARNING, "Update check via DemonZ failed: " + e.getMessage());
                }
            }
        }

        if (normalizedSource.equals("auto") || normalizedSource.equals("modrinth")) {
            try {
                for (UpdateCandidate candidate : modrinthClient.fetchCandidates(platform, mcVersion)) {
                    if (UpdateCandidate.channelAllows(channel, candidate.getVersionType())) {
                        candidates.add(candidate);
                    }
                }
            } catch (Exception e) {
                if (plugin.isEnabled()) {
                    plugin.getLogger().log(Level.WARNING, "Update check via Modrinth failed: " + e.getMessage());
                }
            }
        }

        return candidates;
    }

    static String detectPlatform() {
        if (FoliaAdapter.isFolia()) {
            return "folia";
        }
        String serverName = Bukkit.getServer() != null ? Bukkit.getServer().getName() : "";
        String lowered = serverName == null ? "" : serverName.toLowerCase(Locale.ROOT);
        if (lowered.contains("purpur")) return "purpur";
        if (lowered.contains("paper")) return "paper";
        if (lowered.contains("spigot")) return "spigot";
        return "bukkit";
    }

    static String detectMinecraftVersion() {
        MinecraftVersion version = MinecraftVersion.detect();
        return version != null ? version.getDisplayVersion() : "";
    }

    private static final String DISCORD_INVITE = "https://discord.gg/GYsTt96ypf";

    private void notifyAdmins() {
        if (!plugin.isEnabled() || latestCandidate == null) return;

        String downloadUrl = latestCandidate.getDownloadUrl();
        if (downloadUrl == null || downloadUrl.isBlank()) {
            downloadUrl = "https://modrinth.com/plugin/dzeconomy/versions";
        }

        String currentVersion = plugin.getDescription().getVersion();
        String newVersion = latestCandidate.getVersionNumber();
        String source = latestCandidate.getSource();

        String msg = ColorUtil.translate("&a[DZEconomy] &eA new version is available! &7v"
                + currentVersion + " &8-> &fv" + newVersion + " &8(&b" + source + "&8)");
        String msg2 = ColorUtil.translate("&a[DZEconomy] &7Download: &b" + downloadUrl);
        String msg3 = ColorUtil.translate("&a[DZEconomy] &7Support & bug reports: &9" + DISCORD_INVITE);

        for (Player player : FeatureAdapter.get().getOnlinePlayers()) {
            if (player.isOp() || player.hasPermission("dzeconomy.admin.update")) {
                FoliaAdapter.runAtEntity(plugin, player, () -> {
                    player.sendMessage(msg);
                    player.sendMessage(msg2);
                    player.sendMessage(msg3);
                });
            }
        }

        ConsoleCommandSender console = Bukkit.getConsoleSender();
        if (console != null) {
            console.sendMessage(ColorUtil.translate("&8&l&m----------------------------------------"));
            console.sendMessage(ColorUtil.translate("&6&l  DZEconomy &eUpdate Available!"));
            console.sendMessage(ColorUtil.translate("  &7Installed&8: &cv" + currentVersion
                    + " &8-> &7Latest&8: &av" + newVersion + " &8(&b" + source + "&8)"));
            console.sendMessage(ColorUtil.translate("  &7Download&8: &b" + downloadUrl));
            console.sendMessage(ColorUtil.translate("  &7Need help or found a bug? Join our Discord&8: &9" + DISCORD_INVITE));
            console.sendMessage(ColorUtil.translate("&8&l&m----------------------------------------"));
        } else {
            plugin.getLogger().info("A new version is available: v" + newVersion
                    + " (via " + source + ")");
            plugin.getLogger().info("Download at: " + downloadUrl);
            plugin.getLogger().info("Join our Discord for support and bug reports: " + DISCORD_INVITE);
        }
    }

    public boolean isUpdateAvailable() {
        return updateAvailable;
    }

    public UpdateCandidate getLatestCandidate() {
        return latestCandidate;
    }

    public ModrinthVersion getLatestVersion() {
        if (latestCandidate == null) return null;
        return new ModrinthVersion(latestCandidate.getVersionNumber(), latestCandidate.getVersionNumber());
    }

    public String getLatestVersionNumber() {
        return latestCandidate != null ? latestCandidate.getVersionNumber() : null;
    }
}
