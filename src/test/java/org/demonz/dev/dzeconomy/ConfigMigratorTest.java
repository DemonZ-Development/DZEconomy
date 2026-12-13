package org.demonz.dev.dzeconomy;

import be.seeseemelk.mockbukkit.MockBukkit;
import be.seeseemelk.mockbukkit.ServerMock;
import org.demonz.dev.dzeconomy.config.ConfigMigrator;
import org.bukkit.configuration.file.FileConfiguration;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.File;

import static org.assertj.core.api.Assertions.assertThat;

class ConfigMigratorTest {

    private ServerMock server;
    private DZEconomy plugin;

    @TempDir
    File tempDir;

    @BeforeEach
    void setUp() {
        server = MockBukkit.mock();
        plugin = MockBukkit.load(DZEconomy.class);
    }

    @AfterEach
    void tearDown() {
        MockBukkit.unmock();
    }

    @Test
    @DisplayName("Migration from v1 to v2 adds new keys")
    void testMigrationV1ToV2AddsNewKeys() {
        FileConfiguration config = plugin.getConfigManager().getConfig();

        config.set("config-version", 1);
        config.set("updates.check-interval", null);
        config.set("updates.modrinth-project-id", null);
        config.set("updates.notify.on-join", null);
        config.set("combat-tag.enabled", null);
        config.set("combat-tag.duration", null);
        config.set("combat-tag.kill-on-logout", null);
        config.set("baltop.limit", null);
        config.set("baltop.cache-minutes", null);
        config.set("payall.enabled", null);

        ConfigMigrator migrator = new ConfigMigrator(plugin);
        migrator.migrate();

        assertThat(config.getInt("config-version")).isEqualTo(ConfigMigrator.CURRENT_CONFIG_VERSION);
        assertThat(config.contains("updates.check-interval")).isTrue();
        assertThat(config.contains("updates.modrinth-project-id")).isTrue();
        assertThat(config.contains("combat-tag.enabled")).isTrue();
        assertThat(config.contains("combat-tag.duration")).isTrue();
        assertThat(config.contains("combat-tag.kill-on-logout")).isTrue();
        assertThat(config.contains("baltop.limit")).isFalse();
        assertThat(config.contains("baltop.cache-minutes")).isFalse();
        assertThat(config.contains("payall.enabled")).isFalse();
    }

    @Test
    @DisplayName("Migration from v1 to v2 removes deprecated auto-update keys")
    void testMigrationRemovesDeprecatedAutoUpdateKeys() {
        FileConfiguration config = plugin.getConfigManager().getConfig();

        config.set("config-version", 1);
        config.set("auto-update", true);
        config.set("runtime-auto-update", true);

        ConfigMigrator migrator = new ConfigMigrator(plugin);
        migrator.migrate();

        assertThat(config.contains("auto-update")).isFalse();
        assertThat(config.contains("runtime-auto-update")).isFalse();
    }

    @Test
    @DisplayName("No migration needed when already at current version")
    void testNoMigrationNeededWhenCurrent() {
        FileConfiguration config = plugin.getConfigManager().getConfig();

        int versionBefore = config.getInt("config-version", -1);
        assertThat(versionBefore).isEqualTo(ConfigMigrator.CURRENT_CONFIG_VERSION);

        String existingKey = "baltop.limit";
        int limitBefore = config.getInt(existingKey);

        ConfigMigrator migrator = new ConfigMigrator(plugin);
        migrator.migrate();

        assertThat(config.getInt("config-version")).isEqualTo(ConfigMigrator.CURRENT_CONFIG_VERSION);
        assertThat(config.getInt(existingKey)).isEqualTo(limitBefore);
    }

    @Test
    @DisplayName("Migration creates backup before migrating")
    void testBackupIsCreated() {
        FileConfiguration config = plugin.getConfigManager().getConfig();

        config.set("config-version", 1);
        plugin.getConfigManager().saveConfig();

        ConfigMigrator migrator = new ConfigMigrator(plugin);
        migrator.migrate();

        File backupDir = new File(plugin.getDataFolder(), "backups");
        assertThat(backupDir).exists();
        assertThat(backupDir.isDirectory()).isTrue();

        File[] backupFiles = backupDir.listFiles((dir, name) -> name.startsWith("config_v1_backup_"));
        assertThat(backupFiles).isNotNull();
        assertThat(backupFiles.length).isGreaterThan(0);
    }

    @Test
    @DisplayName("Migration preserves existing values that are not deprecated")
    void testMigrationPreservesExistingValues() {
        FileConfiguration config = plugin.getConfigManager().getConfig();

        config.set("config-version", 1);
        config.set("storage.type", "MYSQL");

        ConfigMigrator migrator = new ConfigMigrator(plugin);
        migrator.migrate();

        assertThat(config.getString("storage.type")).isEqualTo("MYSQL");
    }

    @Test
    @DisplayName("Migration does not overwrite existing v2 keys during v1->v2 migration")
    void testMigrationDoesNotOverwriteExistingV2Keys() {
        FileConfiguration config = plugin.getConfigManager().getConfig();

        config.set("config-version", 1);
        config.set("updates.check-interval", 43200);

        ConfigMigrator migrator = new ConfigMigrator(plugin);
        migrator.migrate();

        assertThat(config.getInt("updates.check-interval")).isEqualTo(43200);
    }

    @Test
    @DisplayName("CURRENT_CONFIG_VERSION is 4")
    void testCurrentConfigVersionIs4() {
        assertThat(ConfigMigrator.CURRENT_CONFIG_VERSION).isEqualTo(4);
    }
}
