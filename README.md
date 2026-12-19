<div align="center">

<img src="assets/bannerv2-release.webp" alt="DZEconomy Banner" width="100%">

# DZEconomy

### Multi-Currency Economy Plugin for Minecraft (`1.20.4` to `26.4.1`)

[![Version](https://img.shields.io/badge/version-2.4.0-gold?style=for-the-badge)](https://github.com/DemonZ-Development/DZEconomy/releases)
[![License](https://img.shields.io/badge/license-GPL%20v3-blue?style=for-the-badge)](https://www.gnu.org/licenses/gpl-3.0.en.html)
[![Java](https://img.shields.io/badge/java-17+-orange?style=for-the-badge)](https://adoptium.net/)
[![Paper](https://img.shields.io/badge/paper-1.20.4--26.4.1-green?style=for-the-badge)](https://papermc.io/)

[![Modrinth](https://img.shields.io/badge/Modrinth-Download-brightgreen?style=for-the-badge&logo=modrinth)](https://modrinth.com/plugin/dzeconomy)
[![Discord](https://img.shields.io/badge/Discord-Join-5865F2?style=for-the-badge&logo=discord&logoColor=white)](https://discord.com/invite/GYsTt96ypf)
[![Wiki](https://img.shields.io/badge/Wiki-Read-informational?style=for-the-badge)](https://github.com/DemonZ-Development/DZEconomy/wiki)

</div>

---

DZEconomy ships three independent currencies in one jar with no required dependencies: **Money** (`$`), **MobCoins** (`⛃`), and **Gems** (`◆`). It runs on **Bukkit**, **Spigot**, **Paper**, **Purpur**, and **Folia** from Minecraft **1.20.4** through **26.4.1** (all `26.x` releases).

Version `2.4.0` folds all unreleased `2.2.0` and `2.3.0` work into a single release. It includes a batched transaction ledger, shared bank accounts (Vault bank API), a wallet GUI, recurring payouts, Discord-compatible webhooks, optional Redis multi-server sync, mob reward kill streaks and events, offline payments, large-transfer confirmations, multi-group LuckPerms rank resolution, portable balance snapshots, and a dual-source DemonZ + Modrinth update checker.

Gradle compiles the plugin against the Paper `26.4.1` API with JDK 25 and targets Java 17 bytecode (`options.release = 17`). One jar runs on Java 17, 21, and 25 servers.

---

## Feature Summary & Defaults

| Area | What It Does | Default State |
|------|--------------|---------------|
| Currencies | Money (`$`, 2 decimals, starts at `500.00`), MobCoins (`⛃`, 0 decimals), Gems (`◆`, 0 decimals). Disable any currency to hide its commands. | All three enabled |
| Storage | `SQLITE` (`data.db`), `MYSQL` (HikariCP, `pool-size: 10`), and `FLATFILE` YAML. Live migration with `/economy migrate <from> <to>`. | `SQLITE` |
| Transaction Ledger | Batched audit log in `dze_transactions` (SQLite/MySQL) or `transactions.yml` (FlatFile), with `/money history`, supply, tax, and audit reports. | Enabled |
| Banks & Wallet | Shared accounts stored in `dze_banks` (SQLite/MySQL) or `banks.yml` (FlatFile), exposed to Vault when Vault is installed. Configurable 3-row Wallet GUI. | Banks off, Wallet GUI on |
| Combat Tag & PvP | Locks economy transfers during combat (15s default, `kill-on-logout: true`). PvP drops take `5%` Money, `2%` MobCoins, `0%` Gems with `$100` minimum protection. | Both enabled |
| Mob Rewards | `neutral`, `easy`, `hard`, `boss`, and `custom` (MythicMobs internal name lookup, stripped custom names, `SNOW_GOLEM` alias). Kill streaks (`3`/`5`/`10` kills within 10s), global multipliers, and weekend/night/custom events. | Rewards and streaks on, events off |
| Rank Multipliers | Optional LuckPerms group mapping with `multiplier-stacking` (`highest`, `multiply`, or `add`, capped at `100x`), transfer tax overrides, cooldown reduction, daily limit boost, combat-tag bypass, and interest. | Uses `default` rank without LuckPerms |
| Transfers | Optional daily limits, cooldowns, offline payments, and in-GUI confirmation threshold (`confirm-threshold`). | Extra limits off |
| Payouts & Webhooks | Timed player payouts with permission/playtime filters, plus async Discord-compatible transaction webhooks. | Both off |
| Multi-Server Sync | Optional Redis pub/sub sync using a built-in RESP client (no extra plugin needed). | Off |
| Messages & Clients | Legacy `&` colors, hex `&#RRGGBB`, MiniMessage tags, `bedrock.strip-hex`, and language overlays (`messages_es.yml` bundled). | `language: en`, MiniMessage on |
| Update Checker | Queries both `demonz.org` and Modrinth (`source: auto`) and prints colored console notices to join Discord for support. | Enabled (`21600s` interval) |

See the [Version Coverage Wiki](https://github.com/DemonZ-Development/DZEconomy/wiki/Version-Coverage) for version-detection and compatibility notes.

---

## Quick Setup

1. Download `DZEconomy-2.4.0.jar` from [Modrinth](https://modrinth.com/plugin/dzeconomy) or [GitHub Releases](https://github.com/DemonZ-Development/DZEconomy/releases).
2. Drop the jar into `plugins/`.
3. Start or restart the server once to generate configs and `data.db`.
4. Edit `plugins/DZEconomy/config.yml`, `ranks.yml`, and `mob-rewards.yml`.
5. Run `/economy reload` to apply changes.

Optional plugins (`softdepend`): [PlaceholderAPI](https://modrinth.com/plugin/placeholderapi), [LuckPerms](https://modrinth.com/plugin/luckperms), and Vault.

---

## Commands

### Player Commands
| Command | Aliases | Purpose |
|---------|---------|---------|
| `/money`, `/mobcoin`, `/gem` | `/bal`, `/balance`, `/mobcoins`, `/mc`, `/gems` | Check balance, send, request, accept, deny, view top, view history, or open wallet |
| `/wallet` | `/walletgui` | Open the wallet overview GUI |
| `/bank` | `/banks` | `create`, `delete`, `list`, `balance`, `deposit`, `withdraw`, `addmember`, `removemember`, `info` |
| `/economy info` / `/economy credits` | `/econ`, `/dzeconomy`, `/dze` | View plugin details and credits |

### Admin Commands
- `/economy reload` - Reload configuration and feature managers
- `/economy status` / `/economy version` - View runtime status and version info
- `/economy give <player> <amount> [currency]` - Give any currency from console or chat
- `/economy convert <player> <from> <to> <amount>` - Convert between currencies using configured rates and fees
- `/economy migrate <from> <to>` - Move data between `sqlite`, `mysql`, and `flatfile`
- `/economy baltop [currency] [page]` - Global balance leaderboard
- `/economy history <player> [page]` - Inspect a player's ledger entries
- `/economy supply` / `/economy tax` / `/economy audit` - Economy supply, tax, and audit reports
- `/economy purge <days> confirm` - Remove old ledger entries
- `/economy payout [run|status]` - Trigger or inspect recurring payouts
- `/economy event <start|stop|list|status> [name]` - Control mob reward multiplier events
- `/economy backup` / `/economy restore [file|list]` - Write zip + JSON snapshot backups or restore balances live
- `/economy payall <currency> <amount>` - Pay all online players
- `/<currency> add|remove|set <player> <amount>` - Adjust a player's balance directly

Full reference: [Commands Wiki](https://github.com/DemonZ-Development/DZEconomy/wiki/Commands) and [Permissions Wiki](https://github.com/DemonZ-Development/DZEconomy/wiki/Permissions).

---

## Minimal Configuration Example

```yaml
storage:
  type: SQLITE
  sqlite:
    file: data.db

auto-save:
  interval: 300

currencies:
  money:
    enabled: true
    symbol: "$"
    starting-balance: 500.0
    decimal-places: 2
    max-balance: -1
    min-transaction: 0.01
  mobcoin:
    enabled: true
    symbol: "⛃"
    starting-balance: 0
    decimal-places: 0
    max-balance: -1
    min-transaction: 1
  gem:
    enabled: true
    symbol: "◆"
    starting-balance: 0
    decimal-places: 0
    max-balance: -1
    min-transaction: 1

combat-tag:
  enabled: true
  duration: 15
  kill-on-logout: true

transactions:
  enabled: true
  history-page-size: 8
  retention-days: 0

banks:
  enabled: false
  currency: money
  max-per-player: 3

payouts:
  enabled: false
  interval-minutes: 60
  currency: money
  amount: 100

sync:
  enabled: false
  type: redis

language: en
messages:
  minimessage: true
```

Full config docs: [Configuration Wiki](https://github.com/DemonZ-Development/DZEconomy/wiki/Configuration).

---

## Developer API

### Maven (JitPack)
```xml
<repository>
    <id>jitpack</id>
    <url>https://jitpack.io/</url>
</repository>

<dependency>
    <groupId>com.github.DemonZ-Development</groupId>
    <artifactId>DZEconomy</artifactId>
    <version>2.4.0</version>
    <scope>provided</scope>
</dependency>
```

### Gradle (JitPack)
```groovy
repositories {
    maven { url 'https://jitpack.io' }
}

dependencies {
    compileOnly 'com.github.DemonZ-Development:DZEconomy:2.4.0'
}
```

> Canonical Maven `groupId` is `org.demonz.dev`. JitPack serves GitHub releases under `com.github.DemonZ-Development`.

```java
DZEconomy dzeconomy = (DZEconomy) Bukkit.getPluginManager().getPlugin("DZEconomy");
DZEconomyAPI economy = dzeconomy.getAPI();

double balance = economy.getBalance(player.getUniqueId(), CurrencyType.MONEY);
economy.addCurrency(player.getUniqueId(), CurrencyType.MOBCOIN, 50);
```

See the [API Wiki](https://github.com/DemonZ-Development/DZEconomy/wiki/API) for full methods and events.

---

## Building from Source

Requirements: JDK 25 (compiles against Paper `26.4.1`) and Git. Gradle provisions Java 21 automatically for MockBukkit `1.20` tests.

```bash
git clone https://github.com/DemonZ-Development/DZEconomy.git
cd DZEconomy
./gradlew build
```

Output jar: `build/libs/DZEconomy-2.4.0.jar` (Java 17 bytecode).

---

## Sponsored By

[![Nexeu Hosting](https://whodoesntloveavatars.s3.fra.databucket.eu/assets/promo.png)](https://nexeu.zip)

---

## Links

| Resource | URL |
|----------|-----|
| Modrinth | [modrinth.com/plugin/dzeconomy](https://modrinth.com/plugin/dzeconomy) |
| Discord | [discord.com/invite/GYsTt96ypf](https://discord.com/invite/GYsTt96ypf) |
| Wiki | [github.com/DemonZ-Development/DZEconomy/wiki](https://github.com/DemonZ-Development/DZEconomy/wiki) |
| Issues | [github.com/DemonZ-Development/DZEconomy/issues](https://github.com/DemonZ-Development/DZEconomy/issues) |
| Source | [github.com/DemonZ-Development/DZEconomy](https://github.com/DemonZ-Development/DZEconomy) |
| Website | [demonz.org](https://demonz.org) |

---

DZEconomy v2.4.0 by [DemonZ Development](https://github.com/DemonZ-Development) (GNU GPLv3)

[Back to Top](#dzeconomy)

</div>
