![DZEconomy Banner](https://raw.githubusercontent.com/DemonZ-Development/DZEconomy/main/assets/bannerv2-release.png)

# DZEconomy

**Multi-currency economy with ranks, combat tagging, mob rewards, an audit ledger, shared banks, and full Folia support.**

---

## Why Choose DZEconomy?

DZEconomy is a modern economy plugin built for Paper and Folia servers. Instead of a single currency, you get three fully configurable ones out of the box: Money, MobCoins, and Gems. Each has its own settings, commands, and leaderboard.

### Key Highlights

- **3 Currencies** — Money ($), MobCoins (⛃), Gems (◆), each independently configurable
- **Rank Multipliers** — LuckPerms integration with per-currency bonuses, cooldown reduction, and interest
- **Folia Native** — Full region-based scheduling with automatic detection
- **High Performance** — MySQL connection pooling, async database operations, 5-second placeholder cache
- **Combat Tagging** — Blocks economy actions during PvP, with an action bar indicator
- **PvP Loot** — Kill players to take a configurable percentage of their balance
- **Mob Rewards** — Per-mob drops with kill streak bonuses
- **Transaction Ledger** — Batched audit log, paginated history, tax/supply reports, retention
- **Banks & Wallet** — Shared accounts with Vault support and a configurable wallet GUI
- **Automation** — Recurring payouts, Discord-compatible webhooks, optional Redis sync
- **Portable Snapshots** — Restore balances live with `/economy restore`
- **Fully Customizable** — Every message, format, and behavior editable in messages.yml, with MiniMessage and language overlays

---

## Folia Support

DZEconomy works on Folia without any configuration:

- Drops into the `plugins/` folder like any other plugin
- Detects Folia automatically at startup
- Economy actions stay fast and reliable on Folia's multithreaded model
- Works on Folia 1.20.4+

No configuration changes needed. It just works.

---

## Quick Setup

1. Place `DZEconomy-2.4.0.jar` in `plugins/`
2. Restart the server
3. Players can immediately use `/money`, `/mobcoin`, `/gem`
4. Customize `config.yml`, `ranks.yml`, `mob-rewards.yml`
5. `/economy reload` to apply changes

---

## Commands

### Currency Commands (`/money`, `/mobcoin`, `/gem`)

| Command | Description | Permission |
|---------|-------------|------------|
| `/<currency>` | Check balance | `dzeconomy.<currency>.balance` |
| `/<currency> send <player> <amount>` | Send currency | `dzeconomy.<currency>.send` |
| `/<currency> request <player> <amount>` | Request currency | `dzeconomy.<currency>.request` |
| `/<currency> accept <player>` | Accept request | `dzeconomy.<currency>.accept` |
| `/<currency> deny <player>` | Deny request | `dzeconomy.<currency>.deny` |
| `/<currency> top [page]` | Leaderboard | `dzeconomy.<currency>.top` |
| `/<currency> history [player] [page]` | Transaction history | `dzeconomy.<currency>.history` |
| `/<currency> wallet` | Open the wallet GUI | `dzeconomy.wallet` or `dzeconomy.<currency>.wallet` |
| `/<currency> add <player> <amount>` | Add currency | `dzeconomy.<currency>.add` |
| `/<currency> remove <player> <amount>` | Remove currency | `dzeconomy.<currency>.remove` |
| `/<currency> set <player> <amount>` | Set balance | `dzeconomy.<currency>.set` |

### Admin Commands (`/economy`)

| Command | Description | Permission |
|---------|-------------|------------|
| `/economy info` | Plugin info | `dzeconomy.economy.info` |
| `/economy reload` | Reload config | `dzeconomy.admin.reload` |
| `/economy status` | Plugin status | `dzeconomy.admin.status` |
| `/economy convert <player> <from> <to> <amount>` | Convert currency | `dzeconomy.admin.convert` |
| `/economy give <player> <amount> [currency]` | Give currency | `dzeconomy.admin` |
| `/economy migrate <from> <to>` | Migrate storage | `dzeconomy.admin.migrate` |
| `/economy baltop [currency] [page]` | Global leaderboard | `dzeconomy.admin.baltop` |
| `/economy history <player> [page]` | Player history | `dzeconomy.admin.history` |
| `/economy supply` | Supply report | `dzeconomy.admin.supply` |
| `/economy tax` | Tax report | `dzeconomy.admin.tax` |
| `/economy audit` | Admin audit | `dzeconomy.admin.audit` |
| `/economy purge <days> confirm` | Purge old ledger rows | `dzeconomy.admin.purge` |
| `/economy payout [run\|status]` | Recurring payouts | `dzeconomy.admin.payout` |
| `/economy event <start\|stop\|list\|status> [name]` | Mob reward events | `dzeconomy.admin.event` |
| `/economy restore [file\|list]` | Restore balances snapshot | `dzeconomy.admin.restore` |
| `/economy payall <currency> <amount>` | Pay all players | `dzeconomy.admin.payall` |
| `/economy backup` | Create backup | `dzeconomy.admin.backup` |

### Bank Commands (`/bank`)

| Command | Description | Permission |
|---------|-------------|------------|
| `/bank create <name>` | Create a bank | `dzeconomy.bank.create` |
| `/bank delete <name>` | Delete a bank | `dzeconomy.bank.delete` |
| `/bank list` | List your banks | `dzeconomy.bank` |
| `/bank balance <name>` | Bank balance | `dzeconomy.bank` |
| `/bank deposit <name> <amount>` | Deposit | `dzeconomy.bank.deposit` |
| `/bank withdraw <name> <amount>` | Withdraw | `dzeconomy.bank.withdraw` |
| `/bank info <name>` | Bank details | `dzeconomy.bank` |
| `/wallet` | Open the wallet GUI | `dzeconomy.wallet` |

---

## Performance

All database operations run asynchronously and never block the tick loop. On Folia, nothing runs on a central main thread, and balance changes for different players never slow each other down.

---

## Compatibility

| Software | Versions | Java |
|----------|----------|------|
| Paper | 1.20.4 - 26.4.1 | 17+ |
| Folia | 1.20.4 - 26.4.1 | 17+ |
| Spigot | 1.20.4 - 26.4.1 | 17+ |
| Purpur | 1.20.4 - 26.4.1 | 17+ |
| Bukkit | 1.20.4 - 26.4.1 | 17+ |

---

## Links

- **Wiki:** [GitHub Wiki](https://github.com/DemonZ-Development/DZEconomy/wiki)
- **Discord:** [discord.com/invite/GYsTt96ypf](https://discord.com/invite/GYsTt96ypf)
- **GitHub:** [github.com/DemonZ-Development/DZEconomy](https://github.com/DemonZ-Development/DZEconomy)
- **Website:** [demonz.org](https://demonz.org)

---

*DZEconomy v2.4.0 — Made by DemonZ Development*