package org.demonz.dev.dzeconomy.listener;

import org.demonz.dev.dzeconomy.DZEconomy;
import org.demonz.dev.dzeconomy.currency.CurrencyManager;
import org.demonz.dev.dzeconomy.currency.CurrencyType;
import org.demonz.dev.dzeconomy.config.ConfigManager;
import org.demonz.dev.dzeconomy.util.MessagesUtil;
import org.demonz.dev.dzeconomy.util.ColorUtil;

import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.CreatureSpawnEvent;
import org.bukkit.event.entity.EntityDeathEvent;

import java.lang.reflect.Method;
import java.time.DayOfWeek;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.format.DateTimeParseException;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Pattern;

public class EntityDeathListener implements Listener {

    private final DZEconomy plugin;
    private final Map<String, MobRewardData> mobRewardsCache = new ConcurrentHashMap<>();
    
    private volatile boolean rewardsEnabled = true;
    // Immutable snapshots: reloaded on the command thread while events read
    // on region threads, so mutation in place would race on Folia.
    private volatile List<String> worldWhitelist = List.of();
    private volatile List<String> worldBlacklist = List.of();
    private volatile boolean allowSpawnerMobs = false;
    private volatile boolean allowSpawnEggMobs = false;
    private volatile boolean requirePlayerKill = true;
    private volatile double defaultMultiplier = 1.0;
    private volatile double bossBonus = 1.0;
    private volatile double notifyThreshold = 1.0;
    private volatile Set<String> bossTypes = Set.of("ENDER_DRAGON", "WITHER", "ELDER_GUARDIAN");

    private static final Pattern COLOR_STRIP_PATTERN = Pattern.compile("[\u00a7&][0-9a-fA-Fk-oK-orRxX]");

    private static final boolean HAS_PDC;
    static {
        boolean hasPdc = false;
        try {
            Class.forName("org.bukkit.persistence.PersistentDataContainer");
            hasPdc = true;
        } catch (ClassNotFoundException ignored) {}
        HAS_PDC = hasPdc;
    }

    private final Object pdcHelper;
    private final Map<UUID, SplitInfo> activeSplits = new ConcurrentHashMap<>();
    private final Map<UUID, StreakState> playerStreaks = new ConcurrentHashMap<>();
    private final Set<String> activeEvents = ConcurrentHashMap.newKeySet();

    private volatile double globalMultMobcoin = 1.0;
    private volatile double globalMultMoney = 1.0;
    private volatile double globalMultGem = 1.0;

    private volatile boolean killStreaksEnabled = true;
    private volatile long killStreakWindowMs = 10_000L;
    private volatile List<StreakTier> streakTiers = List.of();

    private volatile boolean eventsEnabled = false;
    private volatile boolean weekendEnabled = false;
    private volatile Set<DayOfWeek> weekendDays = Set.of(DayOfWeek.SATURDAY, DayOfWeek.SUNDAY);
    private volatile double weekendMultiplier = 1.0;
    private volatile LocalTime weekendStartTime = null;
    private volatile LocalTime weekendEndTime = null;

    private volatile boolean nightEnabled = false;
    private volatile double nightMultiplier = 1.0;
    private volatile long nightStartTick = 13000L;
    private volatile long nightEndTick = 23000L;

    private volatile Map<String, CustomEvent> customEvents = Map.of();

    private volatile boolean mythicLookupInitialized = false;
    private volatile Method mythicInstMethod;
    private volatile Method mythicGetMobManagerMethod;
    private volatile Method mythicGetActiveMobMethod;

    public EntityDeathListener(DZEconomy plugin) {
        this.plugin = plugin;
        if (HAS_PDC) {
            this.pdcHelper = new PDCHelper(plugin);
        } else {
            this.pdcHelper = null;
        }
        loadRewards();
    }

    public void reload() {
        loadRewards();
    }

    public void loadRewards() {
        mobRewardsCache.clear();
        ConfigManager config = plugin.getConfigManager();
        FileConfiguration mobRewardsConfig = config.getMobRewards();
        
        FileConfiguration mainConfig = config.getConfig();
        rewardsEnabled = mainConfig.getBoolean("mob-rewards.enabled", true);
        
        List<String> whitelist = new ArrayList<>();
        List<String> configuredWhitelist = mainConfig.getStringList("mob-rewards.world-whitelist");
        if (configuredWhitelist != null) {
            for (String w : configuredWhitelist) {
                whitelist.add(w.toLowerCase());
            }
        }
        worldWhitelist = List.copyOf(whitelist);

        List<String> blacklist = new ArrayList<>();
        List<String> configuredBlacklist = mainConfig.getStringList("mob-rewards.world-blacklist");
        if (configuredBlacklist != null) {
            for (String w : configuredBlacklist) {
                blacklist.add(w.toLowerCase());
            }
        }
        worldBlacklist = List.copyOf(blacklist);
        
        allowSpawnerMobs = mainConfig.getBoolean("mob-rewards.allow-spawner-mobs", false);
        allowSpawnEggMobs = mainConfig.getBoolean("mob-rewards.allow-spawn-egg-mobs", false);
        requirePlayerKill = mainConfig.getBoolean("mob-rewards.require-player-kill", true);
        defaultMultiplier = mainConfig.getDouble("mob-rewards.default-multiplier", 1.0);
        bossBonus = mainConfig.getDouble("mob-rewards.boss-bonus", 1.0);
        notifyThreshold = mainConfig.getDouble("mob-rewards.notify-threshold", 1.0);

        List<String> configuredBosses = mainConfig.getStringList("mob-rewards.boss-types");
        if (configuredBosses != null && !configuredBosses.isEmpty()) {
            Set<String> bosses = new HashSet<>();
            for (String type : configuredBosses) {
                bosses.add(type.toUpperCase());
            }
            bossTypes = Set.copyOf(bosses);
        } else {
            bossTypes = Set.of("ENDER_DRAGON", "WITHER", "ELDER_GUARDIAN");
        }

        if (mobRewardsConfig == null) {
            return;
        }

        for (String category : new String[]{"neutral", "easy", "hard", "boss", "custom"}) {
            ConfigurationSection categorySection = mobRewardsConfig.getConfigurationSection(category);
            if (categorySection == null) {
                continue;
            }
            for (String mobName : categorySection.getKeys(false)) {
                String cacheKey = mobName.toUpperCase(Locale.ROOT);
                if (categorySection.isConfigurationSection(mobName)) {
                    ConfigurationSection mobSection = categorySection.getConfigurationSection(mobName);
                    mobRewardsCache.put(cacheKey, parseMobReward(cacheKey, mobSection));
                } else {
                    Object obj = categorySection.get(mobName);
                    mobRewardsCache.put(cacheKey, parseMobRewardLegacy(cacheKey, obj));
                }
            }
        }

        loadGlobalMultipliers(mobRewardsConfig);
        loadKillStreaks(mobRewardsConfig);
        loadEvents(mobRewardsConfig);
    }

    private void loadGlobalMultipliers(FileConfiguration config) {
        globalMultMobcoin = Math.max(0.0, config.getDouble("global-multipliers.mobcoin", 1.0));
        globalMultMoney = Math.max(0.0, config.getDouble("global-multipliers.money", 1.0));
        globalMultGem = Math.max(0.0, config.getDouble("global-multipliers.gem", 1.0));
    }

    private void loadKillStreaks(FileConfiguration config) {
        killStreaksEnabled = config.getBoolean("kill-streaks.enabled", true);
        killStreakWindowMs = Math.max(1L, config.getLong("kill-streaks.window", 10L)) * 1000L;
        List<StreakTier> tiers = new ArrayList<>();
        ConfigurationSection tiersSection = config.getConfigurationSection("kill-streaks.tiers");
        if (tiersSection != null) {
            for (String key : tiersSection.getKeys(false)) {
                int kills;
                try {
                    kills = Integer.parseInt(key.trim());
                } catch (NumberFormatException e) {
                    plugin.getLogger().warning("Invalid kill-streak tier threshold '" + key + "' in mob-rewards.yml");
                    continue;
                }
                if (kills <= 0) continue;
                ConfigurationSection tierSection = tiersSection.getConfigurationSection(key);
                if (tierSection == null) continue;
                double mult = Math.max(0.0, tierSection.getDouble("multiplier", 1.0));
                String message = tierSection.getString("message", "");
                tiers.add(new StreakTier(kills, mult, message));
            }
        }
        tiers.sort((a, b) -> Integer.compare(b.kills(), a.kills()));
        streakTiers = List.copyOf(tiers);
    }

    private void loadEvents(FileConfiguration config) {
        eventsEnabled = config.getBoolean("events.enabled", false);

        weekendEnabled = config.getBoolean("events.weekend.enabled", false);
        weekendMultiplier = Math.max(0.0, config.getDouble("events.weekend.multiplier", 1.0));
        Set<DayOfWeek> parsedDays = EnumSet.noneOf(DayOfWeek.class);
        for (String dayName : config.getStringList("events.weekend.days")) {
            if (dayName == null || dayName.isBlank()) continue;
            try {
                parsedDays.add(DayOfWeek.valueOf(dayName.trim().toUpperCase(Locale.ROOT)));
            } catch (IllegalArgumentException e) {
                plugin.getLogger().warning("Invalid weekend day '" + dayName + "' in mob-rewards.yml");
            }
        }
        if (parsedDays.isEmpty()) {
            parsedDays.add(DayOfWeek.SATURDAY);
            parsedDays.add(DayOfWeek.SUNDAY);
        }
        weekendDays = Set.copyOf(parsedDays);
        weekendStartTime = parseTime(config.getString("events.weekend.start-time", ""));
        weekendEndTime = parseTime(config.getString("events.weekend.end-time", ""));

        nightEnabled = config.getBoolean("events.night.enabled", false);
        nightMultiplier = Math.max(0.0, config.getDouble("events.night.multiplier", 1.0));
        nightStartTick = config.getLong("events.night.start-tick", 13000L);
        nightEndTick = config.getLong("events.night.end-tick", 23000L);

        Map<String, CustomEvent> loadedCustom = new LinkedHashMap<>();
        ConfigurationSection customSection = config.getConfigurationSection("events.custom-events");
        if (customSection != null) {
            for (String rawName : customSection.getKeys(false)) {
                ConfigurationSection ev = customSection.getConfigurationSection(rawName);
                if (ev == null) continue;
                String normalizedName = rawName.trim().toLowerCase(Locale.ROOT);
                double mult = Math.max(0.0, ev.getDouble("multiplier", 1.0));
                String currency = ev.getString("currency", "all");
                if (currency == null || currency.isBlank()) {
                    currency = "all";
                }
                String message = ev.getString("message", "");
                loadedCustom.put(normalizedName, new CustomEvent(rawName, mult, currency.trim().toLowerCase(Locale.ROOT), message));
            }
        }
        customEvents = Collections.unmodifiableMap(loadedCustom);
        activeEvents.removeIf(name -> !customEvents.containsKey(name));
    }

    private LocalTime parseTime(String raw) {
        if (raw == null || raw.isBlank()) {
            return null;
        }
        try {
            return LocalTime.parse(raw.trim());
        } catch (DateTimeParseException e) {
            plugin.getLogger().warning("Invalid event time '" + raw + "' in mob-rewards.yml; expected HH:mm.");
            return null;
        }
    }

    public void removePlayer(UUID uuid) {
        if (uuid != null) {
            playerStreaks.remove(uuid);
        }
    }

    public boolean startEvent(String name) {
        if (name == null || name.isBlank()) return false;
        String key = name.trim().toLowerCase(Locale.ROOT);
        CustomEvent event = customEvents.get(key);
        if (event == null) return false;
        activeEvents.add(key);
        if (event.message() != null && !event.message().isBlank()) {
            String formatted = ColorUtil.translate(event.message());
            for (Player player : org.demonz.dev.dzeconomy.adapter.FeatureAdapter.get().getOnlinePlayers()) {
                org.demonz.dev.dzeconomy.util.FoliaAdapter.runAtEntity(plugin, player, () -> player.sendMessage(formatted));
            }
        }
        return true;
    }

    public boolean stopEvent(String name) {
        if (name == null || name.isBlank()) return false;
        return activeEvents.remove(name.trim().toLowerCase(Locale.ROOT));
    }

    public void stopAllEvents() {
        activeEvents.clear();
    }

    public Set<String> getActiveEvents() {
        return Set.copyOf(activeEvents);
    }

    public Set<String> getConfiguredEventNames() {
        return Set.copyOf(customEvents.keySet());
    }

    public CustomEvent getCustomEvent(String name) {
        if (name == null) return null;
        return customEvents.get(name.trim().toLowerCase(Locale.ROOT));
    }

    public boolean isEventsEnabled() {
        return eventsEnabled;
    }

    public boolean isWeekendActive(LocalDateTime now) {
        if (!eventsEnabled || !weekendEnabled || now == null) return false;
        if (!weekendDays.contains(now.getDayOfWeek())) return false;
        if (weekendStartTime == null || weekendEndTime == null) return true;
        LocalTime time = now.toLocalTime();
        if (!weekendEndTime.isBefore(weekendStartTime)) {
            return !time.isBefore(weekendStartTime) && !time.isAfter(weekendEndTime);
        }
        return !time.isBefore(weekendStartTime) || !time.isAfter(weekendEndTime);
    }

    public boolean isNightActive(long worldTime) {
        if (!eventsEnabled || !nightEnabled) return false;
        long tick = Math.floorMod(worldTime, 24000L);
        if (nightEndTick >= nightStartTick) {
            return tick >= nightStartTick && tick <= nightEndTick;
        }
        return tick >= nightStartTick || tick <= nightEndTick;
    }

    public double evaluateEventMultiplier(CurrencyType currency, long worldTime, LocalDateTime now) {
        double best = 1.0;
        if (isWeekendActive(now)) {
            best = Math.max(best, weekendMultiplier);
        }
        if (isNightActive(worldTime)) {
            best = Math.max(best, nightMultiplier);
        }
        for (String activeKey : activeEvents) {
            CustomEvent event = customEvents.get(activeKey);
            if (event == null) continue;
            if (eventAppliesTo(event.currency(), currency)) {
                best = Math.max(best, event.multiplier());
            }
        }
        return best;
    }

    private boolean eventAppliesTo(String configuredCurrency, CurrencyType currency) {
        if (configuredCurrency == null || configuredCurrency.isBlank() || configuredCurrency.equals("all")) {
            return true;
        }
        CurrencyType target = CurrencyType.fromString(configuredCurrency);
        return target != null && target == currency;
    }

    public StreakResult advanceKillStreak(UUID uuid, long nowMs) {
        if (!killStreaksEnabled || streakTiers.isEmpty() || uuid == null) {
            return new StreakResult(0, 1.0, null);
        }
        StreakState updated = playerStreaks.compute(uuid, (id, existing) -> {
            if (existing != null && nowMs - existing.lastKillMs() <= killStreakWindowMs) {
                return new StreakState(existing.count() + 1, nowMs);
            }
            return new StreakState(1, nowMs);
        });
        int count = updated.count();
        for (StreakTier tier : streakTiers) {
            if (count >= tier.kills()) {
                String msg = count == tier.kills() ? tier.message() : null;
                return new StreakResult(count, tier.multiplier(), msg);
            }
        }
        return new StreakResult(count, 1.0, null);
    }

    private MobRewardData parseMobReward(String mobName, ConfigurationSection section) {
        RewardValue mobcoin = parseRewardValue(section, "mobcoin");
        RewardValue money = parseRewardValue(section, "money");
        RewardValue gem = parseRewardValue(section, "gem");
        double chance = section.getDouble("chance", 1.0);
        String message = section.getString("message", "");
        return new MobRewardData(mobName, mobcoin, money, gem, chance, message);
    }

    private MobRewardData parseMobRewardLegacy(String mobName, Object obj) {
        RewardValue mobcoin;
        if (obj instanceof Number) {
            mobcoin = new RewardValue(((Number) obj).doubleValue());
        } else if (obj instanceof String) {
            try {
                mobcoin = new RewardValue(Double.parseDouble((String) obj));
            } catch (NumberFormatException e) {
                mobcoin = new RewardValue(0.0);
            }
        } else if (obj instanceof Map) {
            Map<?, ?> map = (Map<?, ?>) obj;
            Object minObj = map.get("min");
            Object maxObj = map.get("max");
            if (minObj instanceof Number && maxObj instanceof Number) {
                mobcoin = new RewardValue(((Number) minObj).doubleValue(), ((Number) maxObj).doubleValue());
            } else if (map.get("amount") instanceof Number) {
                mobcoin = new RewardValue(((Number) map.get("amount")).doubleValue());
            } else {
                mobcoin = new RewardValue(0.0);
            }
        } else {
            mobcoin = new RewardValue(0.0);
        }
        return new MobRewardData(mobName, mobcoin, new RewardValue(0.0), new RewardValue(0.0), 1.0, "");
    }

    private RewardValue parseRewardValue(ConfigurationSection parent, String path) {
        if (!parent.contains(path)) {
            return new RewardValue(0.0);
        }
        if (parent.isConfigurationSection(path)) {
            ConfigurationSection sec = parent.getConfigurationSection(path);
            double min = sec.getDouble("min-amount", 0.0);
            if (min == 0.0) {
                min = sec.getDouble("min", 0.0);
            }
            double max = sec.getDouble("max-amount", 0.0);
            if (max == 0.0) {
                max = sec.getDouble("max", 0.0);
            }
            // Guard against inverted ranges (e.g. min set, max left at 0):
            // swap instead of producing negative rolls.
            if (max < min) {
                double tmp = min;
                min = max;
                max = tmp;
            }
            return new RewardValue(min, max);
        }
        double val = parent.getDouble(path, 0.0);
        return new RewardValue(val);
    }

    private void markEntityTag(LivingEntity entity, boolean spawner) {
        if (HAS_PDC && pdcHelper != null) {
            if (spawner) {
                ((PDCHelper) pdcHelper).setSpawner(entity);
            } else {
                ((PDCHelper) pdcHelper).setSpawnEgg(entity);
            }
            return;
        }
        try {
            String key = spawner ? "dzeconomy-spawner" : "dzeconomy-spawn-egg";
            Class<?> metaClass = Class.forName("org.bukkit.metadata.FixedMetadataValue");
            Object metaValue = metaClass.getConstructor(org.bukkit.plugin.Plugin.class, Object.class)
                    .newInstance(plugin, Boolean.TRUE);
            Class<?> metadataValueClass = Class.forName("org.bukkit.metadata.MetadataValue");
            entity.getClass().getMethod("setMetadata", String.class, metadataValueClass)
                    .invoke(entity, key, metaValue);
        } catch (Throwable ignored) {
        }
    }

    private boolean hasEntityTag(LivingEntity entity, boolean spawner) {
        if (HAS_PDC && pdcHelper != null) {
            return spawner ? ((PDCHelper) pdcHelper).isSpawner(entity) : ((PDCHelper) pdcHelper).isSpawnEgg(entity);
        }
        try {
            String key = spawner ? "dzeconomy-spawner" : "dzeconomy-spawn-egg";
            return Boolean.TRUE.equals(entity.getClass().getMethod("hasMetadata", String.class).invoke(entity, key));
        } catch (Throwable ignored) {
            return false;
        }
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onCreatureSpawn(CreatureSpawnEvent event) {
        CreatureSpawnEvent.SpawnReason reason = event.getSpawnReason();
        if (reason == CreatureSpawnEvent.SpawnReason.SPAWNER) {
            markEntityTag(event.getEntity(), true);
        } else if (reason == CreatureSpawnEvent.SpawnReason.SPAWNER_EGG) {
            markEntityTag(event.getEntity(), false);
        } else if (reason == CreatureSpawnEvent.SpawnReason.SLIME_SPLIT) {
            org.bukkit.Location loc = event.getLocation();
            if (loc.getWorld() == null) {
                return;
            }
            for (SplitInfo info : activeSplits.values()) {
                if (info.location.getWorld() != null
                        && info.location.getWorld().equals(loc.getWorld())
                        && info.location.distanceSquared(loc) < 4.0) {
                    if (info.isSpawner) {
                        markEntityTag(event.getEntity(), true);
                    }
                    if (info.isSpawnEgg) {
                        markEntityTag(event.getEntity(), false);
                    }
                    break;
                }
            }
        }
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onSlimeSplit(org.bukkit.event.entity.SlimeSplitEvent event) {
        LivingEntity parent = event.getEntity();
        boolean isSpawner = hasEntityTag(parent, true);
        boolean isSpawnEgg = hasEntityTag(parent, false);
        if (isSpawner || isSpawnEgg) {
            UUID parentUuid = parent.getUniqueId();
            activeSplits.put(parentUuid, new SplitInfo(parent.getLocation(), isSpawner, isSpawnEgg));
            org.demonz.dev.dzeconomy.util.FoliaAdapter.runTask(plugin, () -> activeSplits.remove(parentUuid));
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onEntityDeath(EntityDeathEvent event) {
        LivingEntity entity = event.getEntity();

        if (!rewardsEnabled) {
            return;
        }

        String worldName = entity.getWorld().getName().toLowerCase();
        if (!worldWhitelist.isEmpty() && !worldWhitelist.contains(worldName)) {
            return;
        }

        if (!worldBlacklist.isEmpty() && worldBlacklist.contains(worldName)) {
            return;
        }

        boolean isSpawner = hasEntityTag(entity, true);
        boolean isSpawnEgg = hasEntityTag(entity, false);
        
        if (!allowSpawnerMobs && isSpawner) {
            return;
        }
        if (!allowSpawnEggMobs && isSpawnEgg) {
            return;
        }

        Player killer = entity.getKiller();
        if (killer == null) {
            if (requirePlayerKill) {
                return;
            }
            killer = resolveTamingOwner(entity);
            if (killer == null) {
                return;
            }
        }

        String matchedKey = lookupRewardKey(entity.getType().name(), entity);
        MobRewardData rewardData = matchedKey != null ? mobRewardsCache.get(matchedKey) : null;
        if (rewardData == null) {
            return;
        }

        if (java.util.concurrent.ThreadLocalRandom.current().nextDouble() > rewardData.getChance()) {
            return;
        }

        double mobcoinAmt = rewardData.getMobcoin().getAmount();
        double moneyAmt = rewardData.getMoney().getAmount();
        double gemAmt = rewardData.getGem().getAmount();

        if (mobcoinAmt <= 0 && moneyAmt <= 0 && gemAmt <= 0) {
            return;
        }

        double bonus = getRankBonus(killer, entity);
        final UUID killerUuid = killer.getUniqueId();
        final Player rewardPlayer = killer;
        final long worldTime = entity.getWorld().getTime();
        final LocalDateTime now = LocalDateTime.now();

        final StreakResult streak = advanceKillStreak(killerUuid, System.currentTimeMillis());
        final double streakMult = streak.multiplier();
        final double eventMultMobcoin = evaluateEventMultiplier(CurrencyType.MOBCOIN, worldTime, now);
        final double eventMultMoney = evaluateEventMultiplier(CurrencyType.MONEY, worldTime, now);
        final double eventMultGem = evaluateEventMultiplier(CurrencyType.GEM, worldTime, now);

        final String customMessage = rewardData.getMessage();
        final String mobDisplayName = formatMobName(matchedKey.equals("DEFAULT") ? entity.getType().name() : matchedKey);
        final double mobcoinBase = mobcoinAmt * (1.0 + bonus) * defaultMultiplier * globalMultMobcoin * streakMult * eventMultMobcoin;
        final double moneyBase = moneyAmt * (1.0 + bonus) * defaultMultiplier * globalMultMoney * streakMult * eventMultMoney;
        final double gemBase = gemAmt * (1.0 + bonus) * defaultMultiplier * globalMultGem * streakMult * eventMultGem;

        if (streak.message() != null && !streak.message().isBlank()) {
            String streakText = ColorUtil.translate(streak.message()
                    .replace("{kills}", String.valueOf(streak.count()))
                    .replace("{multiplier}", String.valueOf(streak.multiplier())));
            org.demonz.dev.dzeconomy.util.FoliaAdapter.runAtEntity(plugin, rewardPlayer, () -> rewardPlayer.sendMessage(streakText));
        }

        org.demonz.dev.dzeconomy.util.FoliaAdapter.runTaskAsynchronously(plugin, () -> {
            CurrencyManager cm = plugin.getCurrencyManager();

            double rankMultiplierMobcoin = plugin.getRankManager().getMultiplier(killerUuid, CurrencyType.MOBCOIN);
            double rankMultiplierMoney = plugin.getRankManager().getMultiplier(killerUuid, CurrencyType.MONEY);
            double rankMultiplierGem = plugin.getRankManager().getMultiplier(killerUuid, CurrencyType.GEM);

            final double finalMobcoin = roundToCurrency(CurrencyType.MOBCOIN, mobcoinBase * rankMultiplierMobcoin);
            final double finalMoney = roundToCurrency(CurrencyType.MONEY, moneyBase * rankMultiplierMoney);
            final double finalGem = roundToCurrency(CurrencyType.GEM, gemBase * rankMultiplierGem);

            if (finalMobcoin > 0 && cm.isCurrencyEnabled(CurrencyType.MOBCOIN)) {
                if (cm.addBalance(killerUuid, CurrencyType.MOBCOIN, finalMobcoin, org.demonz.dev.dzeconomy.transaction.TransactionType.MOB_REWARD)) {
                    notifyReward(rewardPlayer, killerUuid, finalMobcoin, CurrencyType.MOBCOIN, mobDisplayName, customMessage);
                }
            }

            if (finalMoney > 0 && cm.isCurrencyEnabled(CurrencyType.MONEY)) {
                if (cm.addBalance(killerUuid, CurrencyType.MONEY, finalMoney, org.demonz.dev.dzeconomy.transaction.TransactionType.MOB_REWARD)) {
                    notifyReward(rewardPlayer, killerUuid, finalMoney, CurrencyType.MONEY, mobDisplayName, customMessage);
                }
            }

            if (finalGem > 0 && cm.isCurrencyEnabled(CurrencyType.GEM)) {
                if (cm.addBalance(killerUuid, CurrencyType.GEM, finalGem, org.demonz.dev.dzeconomy.transaction.TransactionType.MOB_REWARD)) {
                    notifyReward(rewardPlayer, killerUuid, finalGem, CurrencyType.GEM, mobDisplayName, customMessage);
                }
            }
        });
    }

    public String lookupRewardKey(String entityTypeName, LivingEntity entity) {
        if (entity != null) {
            String mythicId = resolveMythicMobId(entity);
            if (mythicId != null) {
                String mythicKey = mythicId.trim().toUpperCase(Locale.ROOT);
                if (mobRewardsCache.containsKey(mythicKey)) {
                    return mythicKey;
                }
            }
            String customName = readCustomName(entity);
            if (customName != null && !customName.isBlank()) {
                String stripped = COLOR_STRIP_PATTERN.matcher(customName).replaceAll("").trim().toUpperCase(Locale.ROOT);
                if (mobRewardsCache.containsKey(stripped)) {
                    return stripped;
                }
                String underscored = stripped.replace(' ', '_');
                if (mobRewardsCache.containsKey(underscored)) {
                    return underscored;
                }
            }
        }
        String key = entityTypeName != null ? entityTypeName.toUpperCase(Locale.ROOT) : "";
        if (mobRewardsCache.containsKey(key)) {
            return key;
        }
        if ("SNOW_GOLEM".equals(key) && mobRewardsCache.containsKey("SNOWMAN")) {
            return "SNOWMAN";
        }
        if ("SNOWMAN".equals(key) && mobRewardsCache.containsKey("SNOW_GOLEM")) {
            return "SNOW_GOLEM";
        }
        if (mobRewardsCache.containsKey("DEFAULT")) {
            return "DEFAULT";
        }
        return null;
    }

    private String readCustomName(LivingEntity entity) {
        try {
            Method method = entity.getClass().getMethod("getCustomName");
            Object result = method.invoke(entity);
            return result instanceof String s ? s : null;
        } catch (Throwable ignored) {
            return null;
        }
    }

    private String resolveMythicMobId(LivingEntity entity) {
        if (!mythicLookupInitialized) {
            synchronized (this) {
                if (!mythicLookupInitialized) {
                    try {
                        if (org.bukkit.Bukkit.getPluginManager().getPlugin("MythicMobs") != null) {
                            Class<?> mythicBukkit = Class.forName("io.lumine.mythic.bukkit.MythicBukkit");
                            mythicInstMethod = mythicBukkit.getMethod("inst");
                            mythicGetMobManagerMethod = mythicBukkit.getMethod("getMobManager");
                            Object inst = mythicInstMethod.invoke(null);
                            if (inst != null) {
                                Object manager = mythicGetMobManagerMethod.invoke(inst);
                                if (manager != null) {
                                    mythicGetActiveMobMethod = manager.getClass().getMethod("getActiveMob", UUID.class);
                                }
                            }
                        }
                    } catch (Throwable ignored) {
                        mythicInstMethod = null;
                        mythicGetMobManagerMethod = null;
                        mythicGetActiveMobMethod = null;
                    }
                    mythicLookupInitialized = true;
                }
            }
        }
        if (mythicInstMethod == null || mythicGetMobManagerMethod == null || mythicGetActiveMobMethod == null) {
            return null;
        }
        try {
            Object inst = mythicInstMethod.invoke(null);
            if (inst == null) return null;
            Object manager = mythicGetMobManagerMethod.invoke(inst);
            if (manager == null) return null;
            Object optional = mythicGetActiveMobMethod.invoke(manager, entity.getUniqueId());
            if (optional instanceof Optional<?> opt && opt.isPresent()) {
                Object activeMob = opt.get();
                Object mobType = activeMob.getClass().getMethod("getType").invoke(activeMob);
                if (mobType != null) {
                    Object internalName = mobType.getClass().getMethod("getInternalName").invoke(mobType);
                    return internalName instanceof String s ? s : null;
                }
            }
        } catch (Throwable ignored) {
        }
        return null;
    }

    private void notifyReward(Player player, UUID playerUuid, double amount, CurrencyType type, String mobDisplayName, String customMessage) {
        if (customMessage != null && !customMessage.isEmpty()) {
            String symbol = plugin.getConfigManager().getConfig().getString("currencies." + type.getId() + ".symbol", type.getDefaultSymbol());
            String msg = ColorUtil.translate(customMessage
                .replace("{amount}", plugin.getCurrencyManager().formatAmount(type, amount))
                .replace("{currency}", type.getDisplayName())
                .replace("{symbol}", symbol)
                .replace("{mob}", mobDisplayName));
            org.demonz.dev.dzeconomy.util.FoliaAdapter.runAtEntity(plugin, player, () -> player.sendMessage(msg));
        } else {
            String messageKey = type.getId() + "-earned";
            if (amount >= notifyThreshold) {
                Double cachedBalance = plugin.getCurrencyManager().getCachedBalance(playerUuid, type);
                double newBalance = cachedBalance != null ? cachedBalance : 0.0;
                org.demonz.dev.dzeconomy.util.FoliaAdapter.runAtEntity(plugin, player, () -> {
                    MessagesUtil.sendMessage(player, messageKey,
                            "%amount%", plugin.getCurrencyManager().formatAmount(type, amount),
                            "%mob%", mobDisplayName,
                            "%balance%", plugin.getCurrencyManager().formatAmount(type, newBalance));
                });
            }
        }
    }

    private Player resolveTamingOwner(LivingEntity entity) {
        if (!(entity.getLastDamageCause() instanceof org.bukkit.event.entity.EntityDamageByEntityEvent)) {
            return null;
        }
        org.bukkit.event.entity.EntityDamageByEntityEvent damageEvent =
                (org.bukkit.event.entity.EntityDamageByEntityEvent) entity.getLastDamageCause();
        if (!(damageEvent.getDamager() instanceof org.bukkit.entity.Tameable)) {
            return null;
        }
        org.bukkit.entity.Tameable tameable = (org.bukkit.entity.Tameable) damageEvent.getDamager();
        if (!tameable.isTamed()) {
            return null;
        }
        org.bukkit.entity.AnimalTamer tamer = tameable.getOwner();
        return tamer instanceof Player ? (Player) tamer : null;
    }

    private double roundToCurrency(CurrencyType type, double value) {
        int scale = plugin.getCurrencyManager().getDecimalPlaces(type);
        return org.demonz.dev.dzeconomy.util.MoneyUtil.round(value, scale);
    }

    private double getRankBonus(Player killer, LivingEntity entity) {
        boolean isBoss = bossTypes.contains(entity.getType().name());

        if (!isBoss) {
            return 0.0;
        }

        if (plugin.getRankManager() != null) {
            org.demonz.dev.dzeconomy.rank.Rank rank = plugin.getRankManager().getPlayerRank(killer.getUniqueId());
            if (rank != null && plugin.getConfigManager().getConfig().contains("mob-rewards.rank-bonuses." + rank.getName() + ".boss-multiplier")) {
                return plugin.getConfigManager().getConfig().getDouble(
                        "mob-rewards.rank-bonuses." + rank.getName() + ".boss-multiplier", bossBonus);
            }
        }

        ConfigurationSection ranksSection = plugin.getConfigManager().getRanks().getConfigurationSection("ranks");
        if (ranksSection == null) {
            ranksSection = plugin.getConfigManager().getRanks();
        }
        if (ranksSection != null) {
            for (String rank : ranksSection.getKeys(false)) {
                if (rank.equals("default-rank") || rank.equals("config-version")
                        || rank.equals("multiplier-stacking") || rank.equals("auto-attach-permissions")) {
                    continue;
                }
                if (killer.hasPermission("dzeconomy.rank." + rank)) {
                    return plugin.getConfigManager().getConfig().getDouble(
                            "mob-rewards.rank-bonuses." + rank + ".boss-multiplier", bossBonus);
                }
            }
        }

        return bossBonus;
    }

    private String formatMobName(String name) {
        String[] parts = name.split("_");
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < parts.length; i++) {
            if (i > 0) sb.append(" ");
            sb.append(parts[i].substring(0, 1).toUpperCase())
              .append(parts[i].substring(1).toLowerCase());
        }
        return sb.toString();
    }

    public static class RewardValue {
        private final double flatAmount;
        private final double minAmount;
        private final double maxAmount;
        private final boolean isRange;

        public RewardValue(double flatAmount) {
            this.flatAmount = flatAmount;
            this.minAmount = 0;
            this.maxAmount = 0;
            this.isRange = false;
        }

        public RewardValue(double minAmount, double maxAmount) {
            this.flatAmount = 0;
            this.minAmount = minAmount;
            this.maxAmount = maxAmount;
            this.isRange = true;
        }

        public double getAmount() {
            if (isRange) {
                return minAmount + (java.util.concurrent.ThreadLocalRandom.current().nextDouble() * (maxAmount - minAmount));
            }
            return flatAmount;
        }

        public boolean hasReward() {
            return isRange ? (maxAmount > 0) : (flatAmount > 0);
        }
    }

    public static class MobRewardData {
        private final String mobType;
        private final RewardValue mobcoin;
        private final RewardValue money;
        private final RewardValue gem;
        private final double chance;
        private final String message;

        public MobRewardData(String mobType, RewardValue mobcoin, RewardValue money, RewardValue gem, double chance, String message) {
            this.mobType = mobType;
            this.mobcoin = mobcoin;
            this.money = money;
            this.gem = gem;
            this.chance = chance;
            this.message = message;
        }

        public String getMobType() { return mobType; }
        public RewardValue getMobcoin() { return mobcoin; }
        public RewardValue getMoney() { return money; }
        public RewardValue getGem() { return gem; }
        public double getChance() { return chance; }
        public String getMessage() { return message; }
    }

    public record StreakTier(int kills, double multiplier, String message) {
    }

    public record StreakResult(int count, double multiplier, String message) {
    }

    private record StreakState(int count, long lastKillMs) {
    }

    public record CustomEvent(String name, double multiplier, String currency, String message) {
    }

    private static class SplitInfo {
        private final org.bukkit.Location location;
        private final boolean isSpawner;
        private final boolean isSpawnEgg;

        public SplitInfo(org.bukkit.Location location, boolean isSpawner, boolean isSpawnEgg) {
            this.location = location;
            this.isSpawner = isSpawner;
            this.isSpawnEgg = isSpawnEgg;
        }
    }

    private static class PDCHelper {
        private final org.bukkit.NamespacedKey spawnerKey;
        private final org.bukkit.NamespacedKey spawnEggKey;

        public PDCHelper(org.bukkit.plugin.Plugin plugin) {
            this.spawnerKey = new org.bukkit.NamespacedKey(plugin, "spawner");
            this.spawnEggKey = new org.bukkit.NamespacedKey(plugin, "spawn-egg");
        }

        public void setSpawner(org.bukkit.entity.LivingEntity entity) {
            entity.getPersistentDataContainer().set(spawnerKey, org.bukkit.persistence.PersistentDataType.BYTE, (byte) 1);
        }

        public void setSpawnEgg(org.bukkit.entity.LivingEntity entity) {
            entity.getPersistentDataContainer().set(spawnEggKey, org.bukkit.persistence.PersistentDataType.BYTE, (byte) 1);
        }

        public boolean isSpawner(org.bukkit.entity.LivingEntity entity) {
            return entity.getPersistentDataContainer().has(spawnerKey, org.bukkit.persistence.PersistentDataType.BYTE);
        }

        public boolean isSpawnEgg(org.bukkit.entity.LivingEntity entity) {
            return entity.getPersistentDataContainer().has(spawnEggKey, org.bukkit.persistence.PersistentDataType.BYTE);
        }
    }
}
