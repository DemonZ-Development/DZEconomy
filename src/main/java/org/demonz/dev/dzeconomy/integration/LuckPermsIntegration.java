package org.demonz.dev.dzeconomy.integration;

import org.demonz.dev.dzeconomy.DZEconomy;
import net.luckperms.api.LuckPerms;
import net.luckperms.api.model.user.User;
import net.luckperms.api.node.NodeType;
import net.luckperms.api.node.types.InheritanceNode;
import org.bukkit.Bukkit;
import org.bukkit.plugin.RegisteredServiceProvider;

import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

public class LuckPermsIntegration {

    private final DZEconomy plugin;
    private LuckPerms luckPermsApi;
    private boolean enabled = false;
    private net.luckperms.api.event.EventSubscription<net.luckperms.api.event.user.UserDataRecalculateEvent> subscription;

    private final ConcurrentHashMap<UUID, CachedGroups> groupCache = new ConcurrentHashMap<>();

    private static final long CACHE_DURATION_MS = 30_000;

    public LuckPermsIntegration(DZEconomy plugin) {
        this.plugin = plugin;
    }

    public boolean setup() {
        if (Bukkit.getPluginManager().getPlugin("LuckPerms") == null) {
            plugin.getLogger().info("LuckPerms not found, rank resolution will use defaults.");
            return false;
        }

        try {
            RegisteredServiceProvider<LuckPerms> provider =
                    Bukkit.getServicesManager().getRegistration(LuckPerms.class);
            if (provider == null) {
                plugin.getLogger().warning("LuckPerms service provider not found!");
                return false;
            }

            luckPermsApi = provider.getProvider();
            if (luckPermsApi == null) {
                plugin.getLogger().warning("LuckPerms API instance is null!");
                return false;
            }

            enabled = true;
            registerEventBus();
            plugin.getLogger().info("Successfully hooked into LuckPerms!");
            return true;

        } catch (NoClassDefFoundError e) {
            plugin.getLogger().info("LuckPerms classes not found. Rank resolution will use config defaults.");
            return false;
        } catch (Exception e) {
            plugin.getLogger().warning("Failed to hook into LuckPerms: " + e.getMessage());
            return false;
        }
    }

    public String getPlayerGroup(UUID uuid) {
        CachedGroups cached = fetchGroups(uuid);
        return cached != null ? cached.primaryGroup : null;
    }

    public Set<String> getPlayerGroups(UUID uuid) {
        CachedGroups cached = fetchGroups(uuid);
        if (cached == null || cached.groups.isEmpty()) {
            return Collections.emptySet();
        }
        return Collections.unmodifiableSet(new LinkedHashSet<>(cached.groups));
    }

    private CachedGroups fetchGroups(UUID uuid) {
        if (!enabled || luckPermsApi == null) return null;

        CachedGroups cached = groupCache.get(uuid);
        if (cached != null && !cached.isExpired()) {
            return cached;
        }

        try {
            User user = luckPermsApi.getUserManager().getUser(uuid);
            if (user == null) {
                loadUserAsync(uuid);
                return cached;
            }

            CachedGroups fresh = snapshot(user);
            groupCache.put(uuid, fresh);
            return fresh;

        } catch (Exception e) {
            plugin.getLogger().warning("Error getting LuckPerms groups for " + uuid + ": " + e.getMessage());
            return cached;
        }
    }

    static CachedGroups snapshot(User user) {
        Set<String> groups = new LinkedHashSet<>();
        String primary = user.getPrimaryGroup();
        if (primary != null && !primary.isBlank()) {
            groups.add(primary);
        }
        for (InheritanceNode node : user.getNodes(NodeType.INHERITANCE)) {
            String groupName = node.getGroupName();
            if (groupName != null && !groupName.isBlank()) {
                groups.add(groupName);
            }
        }
        return new CachedGroups(primary, groups);
    }

    private void loadUserAsync(UUID uuid) {
        if (luckPermsApi == null) return;

        luckPermsApi.getUserManager().loadUser(uuid).thenAccept(user -> {
            if (user != null) {
                groupCache.put(uuid, snapshot(user));
            }
        }).exceptionally(throwable -> {
            plugin.getLogger().warning("Failed to load LuckPerms user " + uuid + ": " + throwable.getMessage());
            return null;
        });
    }

    public void invalidateCache(UUID uuid) {
        groupCache.remove(uuid);
    }

    public void removePlayer(UUID uuid) {
        groupCache.remove(uuid);
    }

    public boolean isEnabled() {
        return enabled;
    }

    public LuckPerms getApi() {
        return luckPermsApi;
    }

    private void registerEventBus() {
        if (luckPermsApi == null) return;
        this.subscription = luckPermsApi.getEventBus().subscribe(plugin, net.luckperms.api.event.user.UserDataRecalculateEvent.class, event -> {
            UUID uuid = event.getUser().getUniqueId();
            invalidateCache(uuid);
            if (plugin.getRankManager() != null) {
                plugin.getRankManager().loadPlayerRank(uuid);
            }
        });
    }

    public void cleanup() {
        if (subscription != null) {
            subscription.close();
            this.subscription = null;
        }
        enabled = false;
        luckPermsApi = null;
    }

    static final class CachedGroups {
        final String primaryGroup;
        final Set<String> groups;
        final long timestamp;

        CachedGroups(String primaryGroup, Set<String> groups) {
            this.primaryGroup = primaryGroup;
            this.groups = groups != null ? Collections.unmodifiableSet(new LinkedHashSet<>(groups)) : Collections.emptySet();
            this.timestamp = System.currentTimeMillis();
        }

        boolean isExpired() {
            return System.currentTimeMillis() - timestamp > CACHE_DURATION_MS;
        }
    }
}
