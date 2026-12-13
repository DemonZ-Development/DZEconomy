# 📋 Changelog

All notable changes to DZEconomy will be documented in this file.

The format is based on [Keep a Changelog](https://keepachangelog.com/en/1.1.0/), and this project adheres to [Semantic Versioning](https://semver.org/spec/v2.0.0.html).

---

## [2.3.0] — 2026-10-23

This release turns DZEconomy into a complete economy platform: auditable
transactions, public API events, shared bank accounts, a wallet GUI, recurring
payouts, webhooks, multi-server Redis sync, offline payments, and cached
leaderboards. Everything remains in one jar and the same Java 17 bytecode runs
from Minecraft 1.20.4 through 26.3.

### Added

- **Transaction ledger.** Every balance change can be written to an auditable
  ledger (`dze_transactions` for SQLite/MySQL, `transactions.yml` for FlatFile)
  with signed deltas, counterparties, balances after, and a transaction type.
  Entries are batched asynchronously and optional retention purges old rows.
- **Public API events.** `BalanceChangeEvent` is cancellable and fires before a
  balance is modified; `EconomyTransactionEvent` fires for every ledger entry.
  Both are safe for third-party integrations and are documented on the API page.
- **Transaction history.** `/money history [player] [page]` and the matching
  `/mobcoin` and `/gem` commands show recent activity. `/economy history
  <player> [page]` provides the admin view.
- **Banks.** `/bank create`, `delete`, `deposit`, `withdraw`, `addmember`,
  `removemember`, `balance`, `info` and `list` manage shared accounts persisted
  in `banks.yml`. Vault's bank API is fully backed by the same accounts.
- **Wallet GUI.** `/wallet` (or `/money wallet`) opens a configurable overview
  with every enabled currency, a history button, and a bank shortcut. The GUI
  is identified by its inventory holder rather than by title.
- **Recurring payouts.** Configurable interval, amount, currency, permission,
  minimum playtime, and notifications. Entries use the `PAYOUT` ledger type and
  `/economy payout run|status` can trigger or inspect a round.
- **Discord-compatible webhooks.** Asynchronous transaction notifications with
  filters for type and minimum amount, optional UUID display, and a custom
  server name. Delivery never blocks a balance change.
- **Redis multi-server sync.** Optional pub/sub synchronisation using a built-in
  RESP client (no Jedis/Lettuce dependency). Only signed balance deltas are
  broadcast, with echo suppression and automatic reconnect.
- **Offline payments.** `transfer.offline-payments.enabled` lets `/money send`
  target players who are offline; a dedicated confirmation message is shown.
- **Cached leaderboards.** A shared TTL cache powers `/money top` and
  `/economy baltop` so scoreboards and placeholders do not hit storage on every
  update.
- **Economy reports and maintenance.** `/economy supply`, `tax`, `audit`,
  `purge <days> confirm`, and `restore <snapshot|list>` give staff visibility and
  safe recovery tools. `backup` now also writes a portable JSON balances
  snapshot, and restore creates a safety snapshot before applying one.
- **Richer PlaceholderAPI placeholders.** Net worth, bank balance/count,
  transaction count, per-currency position, and cached top entries:
  `%dz_top_<currency>_<n>%`, `%dz_top_<currency>_<n>_name%`,
  `%dz_top_<currency>_<n>_short%`, and `%dz_<currency>_position%`.
- **Language overlays and formatting.** `messages_es.yml` ships as an example
  overlay; set `language: es` to use it. MiniMessage tags are parsed when
  Adventure is available, and `bedrock.strip-hex` removes `&#RRGGBB` colours for
  clients that need them removed.
- **New config sections.** `transactions`, `banks`, `webhooks`, `payouts`,
  `wallet`, `leaderboard`, `sync`, `bedrock`, `messages`, and
  `transfer.offline-payments`.

### Changed

- `/money top` and `/economy baltop` read from the leaderboard cache.
- `/economy reload` now reloads the ledger, webhooks, payouts, Redis sync,
  leaderboard cache, and language overlay in addition to the existing config.
- `/economy info` reports the active language; bStats includes storage,
  language, ledger, bank, webhook, sync, and enabled-currency charts.
- Version bumped to **2.3.0** across the build, plugin metadata, docs, and
  marketplace listings.

### Fixed

- Bank withdrawals cannot push a wallet past `max-balance`; a failed wallet
  credit rolls the bank balance back.
- Bank operations are serialised so concurrent deposits/withdrawals and
  membership changes cannot corrupt `banks.yml`.
- Redis deltas are applied on the server thread and only for already-cached
  accounts, avoiding both cross-thread access and double application.
- Webhook names come from cached player data, so delivery threads never touch
  the server's offline-player lookup.
- Language overlays fall back key-by-key to `messages.yml`.

## [2.2.0] — 2026-10-23

DZEconomy is ready for Minecraft 26.3 and Paper's year-based version scheme. The
plugin is now compiled against the Paper 26.3 API with JDK 25 while continuing to
emit Java 17 bytecode, so the same jar runs on Minecraft 1.20.4 through 26.3.
The build was smoke-tested on Paper 26.3 build 214 (Java 25) and Paper 1.20.4
build 499 (Java 21).

### Added

- **Minecraft 26.x version support.** A new `MinecraftVersion` parser understands
  both the legacy `1.20.4-R0.1-SNAPSHOT` scheme and the year-based
  `26.3`, `26.3.1`, and `26.3.build.214-stable` schemes. Feature adapter selection,
  startup logging, and `/economy version` all use it.
- **26.3 startup diagnostics.** The console now reports the detected Minecraft and
  platform versions, and warns when the server is older than the supported
  1.20 baseline.
- **Version parser tests** covering legacy strings, 26.x builds, pre-releases,
  comparison, and invalid input.
- **`/economy version` Minecraft details.** The command shows the detected
  Minecraft version and flags year-based releases.

### Changed

- **Build modernisation.** Compiles against `io.papermc.paper:paper-api:26.3.build.+`
  using a JDK 25 toolchain, while `options.release = 17` keeps the published jar
  compatible with Java 17+ servers.
- **Gradle 9.8.2** and Shadow `9.6.1` (the old Goooler shadow plugin does not
  support Gradle 9).
- **Java toolchain auto-provisioning** via the Foojay resolver. Tests continue to
  run on a Java 21 launcher against MockBukkit 1.20.
- **CI and JitPack** now build with JDK 25 and run the test suite.
- `plugin.yml` keeps `api-version: '1.20'` on purpose: setting it to `26.3` would
  prevent the jar from loading on 1.20.4 – 1.21.x servers.
- **Package layout.** The Maven group is `org.demonz.dev` and all packages use
  `org.demonz.dev.dzeconomy` (including the shaded `libs` prefix and `plugin.yml`).
  API users need to update imports. JitPack documentation still uses
  `com.github.DemonZ-Development` because JitPack serves GitHub builds under that
  group.
- **Rank perks are enforced.** `bypass-combat-tag`, `reduced-cooldown`,
  `increased-daily-limit`, and Money `interest` (via `InterestTask`) now apply to
  send/accept. Transfer-tax overrides are documented. Permission auto-grant and
  multi-group priority are still planned.

### Fixed

- **Modrinth update checker.** Removed the invalid `game_versions=["any"]` query,
  filtered results to the plugin's loaders, and selected the newest release by
  publish date instead of trusting API ordering.
- **Removed dead GUI cleanup code** that called the deprecated and removed
  `InventoryView#getTitle()` in `PlayerQuitListener` and `RequestTimeoutTask`.
- **Removed duplicate test dependencies and stale repository configuration.**
- New players no longer get starting balances after a storage error. The
  new-player flag is only set when no record exists.
- Placeholders are served from cache with async warm-up instead of blocking reads.
- Vault lookups no longer create junk accounts for unknown names.
  `createPlayerAccount` creates explicitly. Bad amounts rejected. Money scale used
  for digits/format.
- Disabled currencies are skipped everywhere, not just hidden in `/economy info`.
- `min-transaction`, `max-balance`, daily limits, and the
  `below-minimum`/`daily-limit-reached` messages are wired into
  send/request/accept.
- PvP loot rounding uses the currency scale. Amount displays use it too.
- `/economy payall` checks `dzeconomy.admin.payall` like the docs say.
- `/economy status` shows the active backend and reload warns when
  `storage.type` was changed without migrating.
- Mob rewards: name captured on the event thread, `ThreadLocalRandom` rolls,
  immutable config snapshots, inverted ranges fixed.
- Folia schedule failures no longer fall through to the Bukkit scheduler.
- FlatFile sweeps orphaned `*.yml.tmp` files on startup.
- `migrate yaml` works end to end. Rank reload re-resolves properly. Lock map
  evicted on unload. Baltop pages capped at 100.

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

### 🚀 Complete Rewrite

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

[2.3.0]: https://github.com/DemonZ-Development/DZEconomy/releases/tag/v2.3.0
[2.2.0]: https://github.com/DemonZ-Development/DZEconomy/releases/tag/v2.2.0
[2.1.3]: https://github.com/DemonZ-Development/DZEconomy/releases/tag/v2.1.3
[2.1.0]: https://github.com/DemonZ-Development/DZEconomy/releases/tag/v2.1.0
[2.0.0]: https://github.com/DemonZ-Development/DZEconomy/releases/tag/v2.0.0
[1.0.0]: https://github.com/DemonZ-Development/DZEconomy/releases/tag/v1.0.0
