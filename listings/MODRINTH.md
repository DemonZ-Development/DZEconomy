![DZEconomy Banner](https://raw.githubusercontent.com/DemonZ-Development/DZEconomy/main/assets/bannerv2-release.png)

# DZEconomy — Multi-Currency Economy Plugin

**Three currencies, rank multipliers, combat tagging, mob rewards, an auditable ledger, shared banks, and full Folia support. Runs on Minecraft 1.20.4 through 26.4.1 (all 26.x).**

---

## Features

**Three Currencies** — Money ($), MobCoins (⛃), and Gems (◆). Each fully configurable: symbol, decimal places, starting balance, max balance, and transaction limits. Disable any currency to hide its commands.

**Rank Multipliers** — LuckPerms integration with per-currency earning bonuses. Ranks can grant reduced transfer cooldowns, higher daily limits, combat tag bypass, and interest on held balances.

**Combat Tagging** — Economy actions lock while you are in combat, with a configurable tag duration and an action bar indicator.

**PvP Loot** — Kill players to take a percentage of their balance, with per-currency loss rates, minimum balance protection, and world blacklists.

**Mob Rewards** — Configurable rewards for killing mobs across four categories (neutral, easy, hard, boss), with kill streak bonuses and rank multipliers.

**Currency Conversion** — Convert between any two currencies with configurable exchange rates and a transaction fee.

**Balance Leaderboards** — Per-currency and global baltop with pagination and a shared cache.

**Payment Requests** — Request, accept, and deny payments, with a timeout and a pending request cap.

**Transaction Ledger & History** — Every balance change is written to a batched audit ledger with paginated `/money history`, tax and supply reports, and automatic retention.

**Banks & Wallet** — Shared bank accounts with deposits, withdrawals, and members, exposed through Vault. A configurable wallet GUI shows every enabled currency in one place.

**Recurring Payouts** — Timed server rewards with permission, playtime, and notification options.

**Discord Webhooks** — Async transaction notifications with type and amount filters. Delivery never blocks a balance change.

**Redis Sync** — Optional multi-server balance synchronisation using a built-in RESP client. No extra dependency.

**Portable Snapshots** — `/economy backup` writes a JSON balance snapshot alongside the full zip, and `/economy restore` can load it live with a safety snapshot first.

**PlaceholderAPI Support** — 25+ placeholders with 5-second caching, including net worth, bank balances, transaction counts, and leaderboard positions.

**Storage Backends** — SQLite by default, MySQL with connection pooling, and FlatFile migration. Live migration with `/economy migrate`.

**Folia Compatible** — Works on Folia without any configuration. Full region-based scheduling with automatic detection at startup.

**Update Checker** — Dual-source DemonZ and Modrinth update notifications for admins.

**Auto-Save and Backups** — Configurable save intervals and manual backup creation.

**Daily Limits and Cooldowns** — Per-currency transfer limits and cooldowns to keep the economy stable.

**Fully Configurable** — Every message, format, and behavior is editable in `messages.yml`.

---

## Quick Start

1. Download and place `DZEconomy-2.4.0.jar` in your `plugins/` folder
2. Restart your server
3. Players can immediately use `/money`, `/mobcoin`, `/gem`
4. Customize `config.yml`, `ranks.yml`, and `mob-rewards.yml`
5. Run `/economy reload` to apply changes

New players start with **$500.00** by default. That is configurable.

---

## Commands Quick Reference

### Currency Commands (`/money`, `/mobcoin`, `/gem`)

| Command | Description |
|---------|-------------|
| `/<currency>` | Check your balance |
| `/<currency> balance [player]` | Check balance (self or others) |
| `/<currency> send <player> <amount>` | Send currency to a player |
| `/<currency> request <player> <amount>` | Request currency from a player |
| `/<currency> accept <player>` | Accept a payment request |
| `/<currency> deny <player>` | Deny a payment request |
| `/<currency> top [page]` | View balance leaderboard |
| `/<currency> history [player] [page]` | View transaction history |
| `/<currency> wallet` | Open the wallet GUI |
| `/<currency> add <player> <amount>` | Add currency (admin) |
| `/<currency> remove <player> <amount>` | Remove currency (admin) |
| `/<currency> set <player> <amount>` | Set balance (admin) |

### Admin Commands (`/economy`)

| Command | Description |
|---------|-------------|
| `/economy info` | View plugin information |
| `/economy credits` | View credits |
| `/economy reload` | Reload configuration |
| `/economy version` | Version information |
| `/economy status` | Plugin status and stats |
| `/economy convert <player> <from> <to> <amount>` | Convert currency |
| `/economy give <player> <amount> [currency]` | Give currency from console or chat |
| `/economy migrate <from> <to>` | Migrate storage backend |
| `/economy baltop [currency] [page]` | Global leaderboard |
| `/economy history <player> [page]` | Player transaction history |
| `/economy supply` | Currency supply report |
| `/economy tax` | Collected tax report |
| `/economy audit` | Staff and admin audit |
| `/economy purge <days> confirm` | Delete old ledger entries |
| `/economy payout [run\|status]` | Recurring payouts |
| `/economy restore [file\|list]` | Restore a balances snapshot |
| `/economy payall <currency> <amount>` | Pay all online players |
| `/economy backup` | Create data backup |

### Bank Commands (`/bank`)

| Command | Description |
|---------|-------------|
| `/bank create <name>` | Create a shared bank |
| `/bank delete <name>` | Delete a bank |
| `/bank list` | List your banks |
| `/bank balance <name>` | Show a bank balance |
| `/bank deposit <name> <amount>` | Deposit into a bank |
| `/bank withdraw <name> <amount>` | Withdraw from a bank |
| `/bank addmember <name> <player>` | Add a member |
| `/bank removemember <name> <player>` | Remove a member |
| `/bank info <name>` | Bank details |
| `/wallet` | Open the wallet GUI |

---

## Requirements

| Requirement | Minimum |
|-------------|---------|
| Java | 17 or newer (21 recommended; 25 for Minecraft 26.1+) |
| Minecraft | 1.20.4 - 26.4.1 |
| Server Software | Bukkit, Spigot, Paper, Folia, or Purpur |

The same jar runs on servers from Java 17 up to Java 25, and from Minecraft 1.20.4 through 26.4.1. The plugin is compiled against the Paper 26.4.1 API but emits Java 17 bytecode.

## Optional Dependencies

| Plugin | Purpose | Required? |
|--------|---------|-----------|
| [PlaceholderAPI](https://modrinth.com/plugin/placeholderapi) | Placeholders for scoreboards, chat, etc. | No |
| [LuckPerms](https://modrinth.com/plugin/luckperms) | Rank detection for the multiplier system | No |

---

## Links

| Resource | URL |
|----------|-----|
| Wiki | [GitHub Wiki](https://github.com/DemonZ-Development/DZEconomy/wiki) |
| Source Code | [GitHub](https://github.com/DemonZ-Development/DZEconomy) |
| Issue Tracker | [GitHub Issues](https://github.com/DemonZ-Development/DZEconomy/issues) |
| Website | [demonz.org](https://demonz.org) |

---

## License

GNU General Public License v3.0

---

*DZEconomy v2.4.0 by DemonZ Development*
