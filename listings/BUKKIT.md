![DZEconomy Banner](https://raw.githubusercontent.com/DemonZ-Development/DZEconomy/main/assets/bannerv2-release.png)

# DZEconomy

**Multi-currency economy plugin** — v2.3.0 by DemonZ Development

---

## About

DZEconomy gives you three currencies out of the box: Money, MobCoins, and Gems. Rank multipliers, combat tagging, PvP loot, and mob rewards come standard. Version 2.3.0 adds an auditable transaction ledger, shared banks, a wallet GUI, recurring payouts, webhooks, and optional Redis sync. Every feature is configurable through YAML files, and all messages can be customized.

---

## Key Features

- **3 Currencies** — Money ($), MobCoins (⛃), Gems (◆), each with independent symbols, decimals, starting balance, max balance, and transaction limits
- **Rank Multipliers** — LuckPerms integration for per-currency earning bonuses, plus cooldown reduction, daily limit increases, combat tag bypass, and interest
- **Combat Tagging** — Blocks economy actions during PvP, with a configurable duration and action bar indicator
- **PvP Loot** — Kill players to take a configurable percentage of their balance, with minimum balance protection and world blacklists
- **Mob Rewards** — Per-mob drops across 4 categories with kill streak bonuses and rank multipliers
- **Currency Conversion** — Convert between currencies with configurable rates and fees
- **Payment Requests** — Request, accept, and deny with a timeout and pending request cap
- **Balance Leaderboards** — Per-currency and global baltop with pagination and a shared cache
- **Transaction Ledger** — Batched audit log with paginated history, tax/supply reports, and retention
- **Banks** — Shared accounts with deposits, withdrawals, members, and Vault bank support
- **Wallet GUI** — Configurable overview of every enabled currency
- **Recurring Payouts** — Timed rewards with permission and playtime filters
- **Webhooks** — Discord-compatible asynchronous transaction notifications
- **Redis Sync** — Optional multi-server balance synchronisation with no extra dependency
- **Portable Snapshots** — Live `/economy backup` and `/economy restore` balance recovery
- **Language Overlays** — MiniMessage support and a bundled `messages_es.yml` example
- **Placeholders** — 25+ PlaceholderAPI placeholders with 5-second caching
- **Storage Backends** — SQLite by default, MySQL with connection pooling, plus FlatFile migration. Live migration between them
- **Folia Native** — Full region-based scheduling with automatic detection
- **Wide Compatibility** — Same jar runs from Java 17 and Minecraft 1.20.4 through Java 25 and Minecraft 26.3
- **Auto-Save and Backups** — Configurable intervals and manual backup creation

---

## Installation

1. Download `DZEconomy-2.3.0.jar`
2. Place it in `plugins/`
3. Restart the server
4. Run `/economy reload` after configuring

**Requirements:** Java 17+ (21 recommended, 25 for Minecraft 26.1+), Minecraft 1.20.4 – 26.3, Bukkit/Spigot/Paper/Folia/Purpur

---

## Quick Start

```
/money           → Check balance
/money send Steve 100  → Send $100
/money history   → Recent transactions
/money wallet    → Open the wallet GUI
/money top       → Leaderboard
/bank create vault      → Create a shared bank
/mobcoin         → MobCoin balance
/gem             → Gem balance
/economy reload  → Apply config changes
```

---

## Configuration

**config.yml** — Storage, currencies, transfer limits, conversion rates, PvP, combat tag, mob rewards, requests, transactions, banks, wallet, payouts, webhooks, sync, updates
**messages.yml** — Every message customizable with color codes, hex colors, MiniMessage gradients
**messages_<code>.yml** — Optional language overlay, with `messages_es.yml` included as an example
**ranks.yml** — Rank definitions with per-currency multipliers, perks, and interest (requires LuckPerms)
**mob-rewards.yml** — Per-mob reward config with categories and kill streaks
**banks.yml** — Shared bank accounts

---

## Links

- **Wiki:** https://github.com/DemonZ-Development/DZEconomy/wiki
- **GitHub:** https://github.com/DemonZ-Development/DZEconomy
- **Issues:** https://github.com/DemonZ-Development/DZEconomy/issues
- **Website:** https://demonzdevelopment.online

---

*DZEconomy v2.3.0 — Licensed under GNU GPLv3 — Made by DemonZ Development*