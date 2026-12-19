# Changelog

All notable changes to DZEconomy will be documented in this file.

The format is based on [Keep a Changelog](https://keepachangelog.com/en/1.1.0/), and this project adheres to [Semantic Versioning](https://semver.org/spec/v2.0.0.html).

---

## [2.4.0] — 2026-12-14

This is a combined release. Everything staged for 2.2.0 and 2.3.0 ships here for the
first time, together with the 2.4.0 work below. There are no separate 2.2.0 or 2.3.0
releases. Upgrading users come from 2.1.3.

The build compiles against the Paper 26.4.1 API with JDK 25 (pinned build:
`26.4.1.build.74-alpha`) while still emitting Java 17 bytecode, so one jar runs on every
supported server from Minecraft 1.20.4 through all 26.x releases (`26.1`–`26.4.1`),
including servers not yet on Java 25.
`api-version` stays at `1.20`.

### Minecraft 26.x support

- Version detection understands both `1.x` and year-based `26.x` strings
  (`MinecraftVersion`); year-based releases are treated as modern for capability checks.
- Compile target moved to the Paper 26.4.1 API (`26.4.1.build.74-alpha`) so upstream
  removals surface at build time.
- CI and JitPack build with JDK 25; tests run on the Java 21 launcher with MockBukkit 1.20.

### Economy platform (staged 2.3.0 work, first release here)

- **Transaction ledger.** Balance changes are written to an auditable ledger
  (`dze_transactions` for SQLite/MySQL, `transactions.yml` for FlatFile) with signed
  deltas, counterparties, balances after, and transaction type. Writes are batched
  asynchronously; retention purge is configurable.
- **Public API events.** Cancellable `BalanceChangeEvent` fires before a balance changes;
  `EconomyTransactionEvent` fires for every ledger entry.
- **Transaction history and reports.** `/money history`, `/economy history`, and staff
  reports (`supply`, `tax`, `audit`, `purge`, `restore`) backed by the ledger.
- **Shared banks and wallet GUI.** `/bank` commands backed by the same accounts Vault's
  bank API uses; `/wallet` opens a holder-identified GUI.
- **Automation.** Recurring payouts, Discord-compatible webhooks, optional Redis pub/sub
  sync (built-in RESP client, no Jedis/Lettuce), offline payments, cached leaderboards.
- **Placeholders and i18n.** Net-worth, bank, position, and top-entry placeholders;
  language overlays with per-key fallback (`messages_es.yml` ships as an example);
  MiniMessage parsing when Adventure is present.

### Ranks completion

- **Multi-group resolution.** All of a player's LuckPerms groups are considered; the
  highest-priority matching rank wins, with the primary group breaking ties.
- **Multiplier stacking.** New `multiplier-stacking` option in `ranks.yml`
  (`highest` default, `multiply`, `add`). Perks, tax, cooldown, and daily-limit effects
  always come from the highest-priority rank. Stacked results cap at 100x.
- **Permission auto-attach.** Opt-in `auto-attach-permissions` attaches each rank's
  `permissions` list with a `PermissionAttachment`, removed on quit, rank change, and
  disable. Defaults to off.

### Bank storage parity

- Banks now persist through the storage backend (`dze_banks`, `dze_bank_members` tables
  on SQLite/MySQL; `banks.yml` remains the FlatFile representation).
- Existing `banks.yml` data imports into SQLite/MySQL automatically on first load; the
  legacy file is archived as `banks.yml.imported.bak` after a successful import.
- `/economy migrate` moves banks between backends. Backups and portable snapshots include
  banks; restoring an older snapshot without a banks section leaves banks untouched.

### GUI completion

- Wallet history and bank buttons now open real GUI screens: paginated transaction
  history, a bank list, and a per-bank screen with deposit/withdraw prompts answered in chat.
- Large transfers can require a confirmation click: set `transfer.confirm-threshold`
  (amount at or above which confirmation is required; `-1` disables).

### Dual-source update checker

- Update checks query both the DemonZ API and the Modrinth API in `auto` mode and offer
  the newer compatible semantic version, filtered by loader, Minecraft version, and channel.
- New `updates.source` (`auto`/`demonz`/`modrinth`), `updates.channel`
  (`stable`/`rc`/`beta`/`alpha`), and `updates.demonz-project-slug` settings.
- Selection compares parsed semantic versions, so stale mirrors and downgrades never
  trigger false update notices. Network failures log once and never block startup.

### Upgrade notes (from 2.1.3)

- `config-version` moves from 3 to 4. `ConfigMigrator` backs up `config.yml` first and
  adds defaults for transfer confirmations, dual-source updates, MySQL SSL, welcome
  messages, and mob reward options; existing values are preserved.
- No permission removals and no API signature changes. `CurrencyType` remains a
  three-value enum in the 2.x line.
- Rollback: restore the backed-up config, keep `banks.yml`/`banks.yml.imported.bak`,
  and reinstall the 2.1.3 jar. New database tables are additive and ignored by 2.1.3.

### Mob rewards and events

- Implemented `global-multipliers`, `kill-streaks` (with per-player window tracking and
  tier notifications), and `events` (weekend schedule, in-game night tick range, and
  custom events controlled via `/economy event start|stop|list|status`).
- Added MythicMobs internal-name detection via reflection, stripped custom-name matching,
  and `SNOW_GOLEM` / `SNOWMAN` alias resolution.
- Stored spawner and spawn-egg tags via PersistentDataContainer on modern servers without
  deprecated metadata writes.

### Fixed

- Bank operations use incremental single-bank persistence, atomic delete-and-refund,
  currency-scale rounding, and Redis bank-sync refresh events.
- Ledger entries now migrate alongside players and banks in `/economy migrate`, and
  snapshots/backups flush dirty player caches and pending ledger records first.
- Dual-source update checks pass Minecraft version filters to Modrinth, allow `rc`
  builds on the `rc` channel, accept `v`-prefixed and `+build` SemVer tags, and rebuild
  clients on `/economy reload`.
- Folia thread safety fixes across rank permission attachments, recurring payouts,
  quit-request notices, and async command callbacks.
- Bank withdrawals cannot push a wallet past `max-balance`; failed credits roll back.
- Bank operations are serialised, so concurrent deposits and membership changes cannot
  corrupt stored banks.
- Redis deltas apply on the server thread for already-cached accounts only, with fixed
  RESP bulk-string framing and synchronized publisher initialization.
- Webhook delivery never touches the server's offline-player lookup, fixes bullet
  encoding, validates target URIs, and never blocks a balance change.
- Language overlays fall back key-by-key to `messages.yml` and support custom files
  placed in the plugin folder without overwriting `messages.yml` on save.
- `PlaceholderAPIExpansion` returns `null` for unknown placeholders instead of `0.00`.
- `ColorUtil` strips `&#RRGGBB`, `<#RRGGBB>`, and `§x` hex codes when `bedrock.strip-hex`
  is enabled.
- Removed dead GUI cleanup code that called the removed `InventoryView#getTitle()`.
- Payout notifications substitute `%symbol%`, ledger migrations ignore duplicate primary keys on SQLite/MySQL, and negative history entries display a leading minus sign.
- Startup and update-available console notices use color formatting and include the Discord support link (`https://discord.gg/GYsTt96ypf`).
- Updated contact email in `CODE_OF_CONDUCT.md` and `SECURITY.md` to `demonzdevelopment@gmail.com`.


## [2.1.3] — 2026-08-05

This update adds the feature adapter layer and fixes a pile of broken messages and
config wiring. The v2.1.3 build already targeted Java 17 bytecode and
`api-version: '1.20'`; earlier documentation claiming Java 8 and Minecraft 1.9
support was incorrect.

### Added

- **Feature adapter layer.** A `FeatureAdapter` picks the right API for the server
  version: `getOnlinePlayers()` handles both the old `Player[]` and the newer
  `Collection`, bungee detection uses pure reflection, and hex colors map to `§x`
  on 1.16+ with a fallback to the nearest legacy color below that.
- **`/economy give <player> <amount> [currency]`.** One admin command to credit any currency. Money is the default; `mobcoin(s)` and `gem(s)` work too. Includes notification messages and tab completion.
- **`storage.sqlite.file` option.** Pick the SQLite database file name. Defaults to `data.db`.

### Removed

- **Dead code.** Deleted `UpdateCheckTask`, `RequestGUIManager` (and the `gui` package), `TransactionLogEntry`, and unused methods across the codebase.
- **Dead config keys.** Unused sections stripped from `config.yml` and `messages.yml` so existing installs don't chase phantom settings.

### Fixed

- **Messages showed "Message not found".** Around twenty messages pointed at `messages.yml` keys that didn't exist. Aliases and placeholder mappings are now correct, so welcome, PvP, payall, convert, and reload messages render properly.
- **New players never got a starting balance.** `isNewPlayer` was never set, so the welcome balance and messages never fired. New players now get their configured starting balance once.
- **Relogging reset cooldowns and daily limits.** Both were kept in memory only. They now persist across restarts.
- **Transfer limits and cooldowns did nothing.** `send`/`request`/`accept` read config keys that didn't exist. They now read `transfer.max-transaction`, `transfer.cooldowns.*`, and `transfer.daily-limit.*`, and honor `allow-self-transfer` and `block-during-combat`.
- **`/money accept` skipped the limits.** Accepting a request now applies the same max-transaction, cooldown, and daily-limit checks as a normal send.
- **PVP loot config was dead.** The death listener read keys that didn't exist and defaulted to wiping 100% of a victim's balance on a kill. It now reads `pvp.loss-percent.*`, `pvp.minimum-balance.*`, `pvp.broadcast.*`, and the world blacklist.
- **Leaderboards showed stale balances.** Baltop read storage directly and lagged behind in-memory balances. Rankings now reflect live cached balances.
- **Killer was told the wrong loot.** The PvP gain message reported the gross amount even though transfer tax reduced it. It now shows the net credited.
- **`{killer}`, `{victim}`, `{mob}`, `{symbol}`, `{timeout}` printed literally.** These placeholders were missing from the replacement table. They now resolve to real values.
- **Convert confirmation showed the wrong amount.** It displayed the input amount instead of what the player actually got after rates and fees. It now reports the received amount.
- **Daily reset wiped lifetime stats.** `resetDailyReceived` zeroed the lifetime `money_received` total. Daily resets now only clear daily counters.
- **Per-player locks leaked.** `playerLocks` entries grew with every join/quit. They now release on player unload.
- **SQLite backups could be torn.** Backups zipped the live WAL file without a checkpoint. A `wal_checkpoint(TRUNCATE)` now runs first.
- **Migration could lie about success.** Failed saves were counted as migrated. Failures are now counted, reported, and abort if a backend can't initialize.
- **`getSpigotConfig()` threw `NoSuchMethodError`.** The bungee detection fallback now uses reflection and catches `Throwable`.
- **Version comparison was wrong.** `1.0-rc10` sorted below `1.0-rc9`. Prerelease identifiers now compare per semver rules.
- **FlatFile hid write failures.** Save methods now return success flags callers report on failure.

## [2.1.0] — 2026-05-28

### Added

- **Server Adapter System** — Version detection and platform-specific behavior via `ServerAdapter` interface
- **LegacyServerAdapter** — Explicit `Class.forName()` SQLite driver loading for Java 8-16 (fixes "No suitable driver found" on older servers)
- **ModernServerAdapter** — SPI-based driver discovery with `Class.forName()` fallback for Java 17+
- **ServerAdapterProvider** — Automatic Java version detection and adapter selection
- **SLF4J Shading** — Relocated to prevent runtime linkage conflicts with other plugins
- **FoliaAdapter migration** — `MigrationManager` now uses `FoliaAdapter` instead of direct `Bukkit.getScheduler()`

### Fixed

- **SQLite JDBC driver not loading** on legacy Paper/Spigot servers (classloader SPI issue)
- **EntityDeathListener dead code** — `requirePlayerKill=false` setting had no effect due to redundant null check
- **Java 14 switch expression** replaced with traditional switch for broader compatibility
- **Shading gaps** — SLF4J, CheckerFramework, and ErrorProne now properly relocated
- **Stale module-info.class** excluded from JAR
- **Stale native-image.properties** excluded from JAR
- **Empty META-INF/versions/9/org/ directories** cleaned from JAR
- **ServerAdapterProvider null safety** — robust handling of edge cases in version detection

## [2.0.0] — 2026-05-28

### Complete Rewrite

DZEconomy v2.0.0 is a ground-up rewrite of the plugin with a modern architecture and dramatically expanded feature set.

### Added

- **Three-Currency System** — Money ($), MobCoins (★), and Gems (◆), each independently configurable
- **Rank Multiplier System** — LuckPerms integration with per-currency earning bonuses
- **Combat Tagging** — Blocks economy actions during PvP combat with action bar indicator
- **PvP Loot System** — Configurable percentage-based balance loss on PvP death
- **Mob Rewards** — Per-mob currency drops across 4 categories with kill streak bonuses
- **Currency Conversion** — Convert between currencies with configurable rates and fees
- **Payment Request System** — Request, accept, deny payments with timeout and GUI
- **PlaceholderAPI Expansion** — 15+ placeholders with 3-second caching
- **MySQL Storage** — HikariCP connection pooling for large servers
- **Flat File Storage** — YAML-based option for testing and small servers
- **Live Storage Migration** — `/economy migrate` command to switch backends without data loss
- **Folia Support** — Full region-based scheduling with automatic detection via `FoliaAdapter`
- **Auto-Save & Backups** — Configurable intervals and manual backup creation
- **Transaction Logging** — Audit log with file rotation for compliance
- **Daily Transfer Limits & Cooldowns** — Per-currency limits and cooldowns to prevent abuse
- **Fully Customizable Messages** — `messages.yml` with color codes, hex colors, and MiniMessage
- **Modrinth Update Checker** — Automatic update notifications for admins
- **Baltop Leaderboards** — Per-currency and global with pagination and caching
- **Developer API** — Public API for third-party plugin integration via JitPack
- **bStats Metrics** — Anonymous usage statistics
- **Purpur Support** — Full compatibility with Purpur server software

### Changed

- Rewritten from scratch with modular architecture
- Minimum Java version: 21
- Minimum Minecraft version: 1.16
- API version set to `1.20`

---

## [1.0.0] — Initial Release

- Basic single-currency economy
- SQLite storage
- Simple balance commands

---

[2.4.0]: https://github.com/DemonZ-Development/DZEconomy/releases/tag/v2.4.0
[2.1.3]: https://github.com/DemonZ-Development/DZEconomy/releases/tag/v2.1.3
[2.1.0]: https://github.com/DemonZ-Development/DZEconomy/releases/tag/v2.1.0
[2.0.0]: https://github.com/DemonZ-Development/DZEconomy/releases/tag/v2.0.0
[1.0.0]: https://github.com/DemonZ-Development/DZEconomy/releases/tag/v1.0.0

