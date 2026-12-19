<div align="center">

<img src="assets/bannerv2-release.png" alt="DZEconomy Banner" width="100%">

<br>

<img src="assets/logo.png" alt="DZEconomy Logo" width="80">

# DZEconomy

### Multi-Currency Economy Plugin for Minecraft

[![Version](https://img.shields.io/badge/version-2.4.0-gold?style=for-the-badge)](https://github.com/DemonZ-Development/DZEconomy/releases)
[![License](https://img.shields.io/badge/license-GPL%20v3-blue?style=for-the-badge)](https://www.gnu.org/licenses/gpl-3.0.en.html)
[![Java](https://img.shields.io/badge/java-17+-orange?style=for-the-badge)](https://adoptium.net/)
[![Paper](https://img.shields.io/badge/paper-1.20.4--26.4.1-green?style=for-the-badge)](https://papermc.io/)

[![Modrinth](https://img.shields.io/badge/Modrinth-Download-brightgreen?style=for-the-badge&logo=modrinth)](https://modrinth.com/plugin/dzeconomy)
[![Discord](https://img.shields.io/badge/Discord-Join-5865F2?style=for-the-badge&logo=discord&logoColor=white)](https://discord.com/invite/GYsTt96ypf)
[![Wiki](https://img.shields.io/badge/Wiki-Read-informational?style=for-the-badge)](https://github.com/DemonZ-Development/DZEconomy/wiki)

</div>

---

DZEconomy is a practical, high-performance economy plugin built for **Paper 1.20.4 - 26.4.1**, **Spigot**, **Folia**, and **Purpur**. It gives you three independent currencies out of the box: **Money**, **MobCoins**, and **Gems**, with configurable symbols, starting balances, and transaction limits. LuckPerms rank multipliers, combat tagging, PvP loot stealing, mob rewards, currency conversion, and SQLite/MySQL storage are included without extra dependencies.

2.4.0 is a combined release (there are no standalone 2.2.0/2.3.0 releases). It adds an auditable transaction ledger, transaction history, shared bank accounts, a wallet GUI with history and bank screens, recurring payouts, Discord webhooks, Redis multi-server sync, cached leaderboards, offline payments, multi-group rank resolution with optional multiplier stacking, large-transfer confirmations, kill streaks, global/event mob reward multipliers, and a dual-source (DemonZ + Modrinth) update checker — still in one jar with no required dependencies.

The build is compiled against the Paper 26.4.1 API (JDK 25) while still emitting Java 17 bytecode, so one jar runs on every supported server from 1.20.4 through all 26.x releases (`26.1`–`26.4.1`) — including servers that are not yet on Java 25.

---

## What this version includes

| Area | Details |
|------|---------|
| Currencies | Money, MobCoins, Gems — each with its own symbol, decimals, and limits |
| Rank system | LuckPerms multi-group resolution, multipliers with optional stacking, tax rates, perks, and combat-tag bypass per rank |
| Economy safety | Combat tagging, blocked actions, minimum balance protection, world blacklists |
| Storage | SQLite by default, plus MySQL with HikariCP and FlatFile migration |
| Audit & history | Batched transaction ledger, paginated history, supply/tax/audit reports, retention and purge |
| Banks & wallet | Shared bank accounts (Vault-compatible, stored in the active backend) and a configurable wallet GUI with history/bank screens |
| Automation | Recurring payouts, Discord-compatible webhooks, Redis multi-server sync |
| Compatibility | Minecraft 1.20.4 - 26.4.1 (all 26.x) on Bukkit, Spigot, Paper, Purpur, and Folia |
| Runtime | Java 17+ (Java 25 required by Paper 26.1+) |

### Minecraft 26.x readiness

DZEconomy 2.4.0 is compiled against
the Paper 26.4.1 API with JDK 25, but the jar still contains Java 17 bytecode. One
artifact therefore works on Minecraft 1.20.4 through 26.4.1 and on Java 17, 21, or
25 servers. Version detection understands both `1.x` and the new year-based
`26.x` scheme.

See [docs/26.4-READINESS.md](docs/26.4-READINESS.md) for the verification details.

---

## Commands

### Player commands
- `/money` — check your balance
- `/mobcoin` — check MobCoins
- `/gem` — check Gems
- `/money send <player> <amount>` — send money (online, or offline when enabled)
- `/money history [page]` — recent transactions
- `/money wallet` or `/wallet` — open the wallet GUI
- `/money top` — money leaderboard
- `/bank create|deposit|withdraw|list|balance|addmember|removemember|delete` — shared bank accounts

### Admin commands
- `/economy reload` — reload config and feature managers
- `/economy status` — plugin status and stats
- `/economy convert <player> <from> <to> <amount>` — convert currencies
- `/economy migrate <from> <to>` — change storage backend
- `/economy baltop [currency] [page]` — global leaderboard
- `/economy history <player> [page]` — player transaction history
- `/economy supply|tax|audit` — economy reports
- `/economy purge <days> confirm` — delete old ledger entries
- `/economy payout [run|status]` — recurring payouts
- `/economy event <start|stop|list|status> [name]` — mob reward events
- `/economy restore <snapshot|list>` — restore a portable balances snapshot
- `/economy backup` — zip backup plus portable snapshot
- `/money add/remove/set <player> <amount>` — adjust balances
- `/mobcoin add/remove/set <player> <amount>` — adjust MobCoins
- `/gem add/remove/set <player> <amount>` — adjust Gems

See the [Commands Wiki](https://github.com/DemonZ-Development/DZEconomy/wiki/Commands) for the full reference.

---

## Configuration

A default `config.yml` is created on first startup. Core sections cover currencies, combat tagging, storage backend, ranks, and messages. Optional sections cover the transaction ledger, banks, wallet GUI, payouts, webhooks, leaderboards, Redis sync, Bedrock formatting, and language overlays. Start with the defaults, then enable the features your server actually uses.

Example currency setup:

```yaml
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

storage:
  type: SQLITE
  sqlite:
    file: data.db

auto-save:
  interval: 300

combat-tag:
  enabled: true
  duration: 15
  kill-on-logout: true
  blocked-actions:
    - send
    - request
    - accept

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

See the [Configuration Wiki](https://github.com/DemonZ-Development/DZEconomy/wiki/Configuration) for every option.

---

## Quick setup

1. Download the latest release from [Modrinth](https://modrinth.com/plugin/dzeconomy) or [GitHub Releases](https://github.com/DemonZ-Development/DZEconomy/releases)
2. Place `DZEconomy-2.4.0.jar` in `plugins/`
3. Restart once
4. Edit `plugins/DZEconomy/config.yml`
5. Run `/economy reload`

---

## Developer API

Hook into DZEconomy from your own plugins with a clean API.

### Maven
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

### Gradle
```groovy
repositories {
    maven { url 'https://jitpack.io' }
}

dependencies {
    compileOnly 'com.github.DemonZ-Development:DZEconomy:2.4.0'
}
```

> Note: the project's canonical Maven `groupId` is `org.demonz.dev` (used for direct and Maven Central publication). JitPack serves GitHub builds under `com.github.DemonZ-Development`, which is what the snippets above use.

### Usage
```java
DZEconomy dzeconomy = (DZEconomy) Bukkit.getPluginManager().getPlugin("DZEconomy");
DZEconomyAPI economy = dzeconomy.getAPI();

double balance = economy.getBalance(player.getUniqueId(), CurrencyType.MONEY);
economy.addCurrency(player.getUniqueId(), CurrencyType.MOBCOIN, 50);
```

See the [API Wiki](https://github.com/DemonZ-Development/DZEconomy/wiki/API) for the full reference.

---

## Building from source

- JDK 25 (required to compile against the Paper 26.4.1 API)
- Git

```bash
git clone https://github.com/DemonZ-Development/DZEconomy.git
cd DZEconomy
./gradlew build
```

The output jar is `build/libs/DZEconomy-2.4.0.jar`. It contains Java 17 bytecode so it
runs on Java 17+ servers. Tests use MockBukkit 1.20 and run on a Java 21 launcher;
Gradle provisions the Java 21 toolchain automatically (see `settings.gradle`).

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

DZEconomy v2.4.0 — Made by [DemonZ Development](https://github.com/DemonZ-Development)

[⬆ Back to Top](#dzeconomy)

</div>
