[![DZEconomy](https://raw.githubusercontent.com/DemonZ-Development/DZEconomy/main/assets/bannerv2-release.webp)](https://demonz.org)
# DZEconomy

DZEconomy is a multi-currency economy plugin for Paper, Folia, Purpur, Spigot, and Bukkit servers. It gives you Money, MobCoins, and Gems in one jar with no required dependencies, plus optional banks, ranks, mob rewards, and cross-server sync.

It is:

* **multi-currency** - Money (`$`), MobCoins (`⛃`), and Gems (`◆`) out of the box, each independently configurable or toggleable.
* **fast** - async database operations, a batched transaction ledger, and cached leaderboards and placeholders.
* **Folia native** - sets `folia-supported: true`, detects Folia automatically at startup, and routes scheduling through region and entity schedulers.
* **flexible** - SQLite (default), MySQL with HikariCP, or FlatFile storage, with live migration via `/economy migrate` and portable JSON snapshots.
* **built for modern servers** - Minecraft `1.20.4` through `26.4.1` in a single Java 17 bytecode jar compiled against the Paper `26.4.1` API.
* **free and open source** - released under GNU GPLv3 with full source code on GitHub.

### Also Included

* **Economy controls** - payment requests, currency conversion with fees, optional daily limits, cooldowns, offline sends, and large-transfer confirmations.
* **Combat & PvP** - 15-second combat tagging (`kill-on-logout` configurable), PvP loot drops with minimum balance protection, and world blacklists.
* **Mob rewards** - category tables (`neutral`, `easy`, `hard`, `boss`, `custom` with MythicMobs support), kill streaks, global multipliers, and events via `/economy event`.
* **Ledger & banks** - `/money history`, supply/tax/audit reports, and optional shared `/bank` accounts with Vault bank API support (`banks.enabled: false` by default).
* **Customization & extras** - MiniMessage and hex colors, `messages_es.yml` language overlay, Bedrock hex stripping, `/wallet` GUI, LuckPerms rank multipliers, PlaceholderAPI (`%dz_*%`), recurring payouts, Discord-compatible webhooks, and Redis sync (built-in client).

For full command tables, permissions, and configuration details, see the [Commands Wiki](https://github.com/DemonZ-Development/DZEconomy/wiki/Commands), [Permissions Wiki](https://github.com/DemonZ-Development/DZEconomy/wiki/Permissions), and [Configuration Wiki](https://github.com/DemonZ-Development/DZEconomy/wiki/Configuration).

### Quick Start
1. Drop `DZEconomy-2.4.0.jar` into your `plugins/` folder (Java `17+` on `1.20.4`, Java `21` on `1.20.5` to `1.21.x`, Java `25` on `26.1+`).
2. Restart your server once to generate configs and `data.db`.
3. Players can use `/money`, `/mobcoin`, `/gem`, and `/wallet` right away.
4. Edit `config.yml`, `ranks.yml`, and `mob-rewards.yml`, then run `/economy reload`.

### Useful Links
For the latest jars and quick updates, head to [demonz.org](https://demonz.org).

Full setup guides, Folia notes, commands, permissions, and API docs live on the [wiki](https://github.com/DemonZ-Development/DZEconomy/wiki). Check there first when configuring optional features like banks, MySQL, or Redis sync.

Support is available on [Discord](https://discord.gg/GYsTt96ypf). If something is unclear or you need help with setup, that is the fastest place to ask.

If you run into a bug, please [open an issue on GitHub](https://github.com/DemonZ-Development/DZEconomy/issues).

---

## Sponsored By

[![Nexeu Hosting](https://whodoesntloveavatars.s3.fra.databucket.eu/assets/promo.png)](https://nexeu.zip)
