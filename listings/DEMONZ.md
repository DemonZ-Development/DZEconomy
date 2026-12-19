![DZEconomy Banner](https://raw.githubusercontent.com/DemonZ-Development/DZEconomy/main/assets/bannerv2-release.webp)

# DZEconomy

Multi-currency economy plugin for **Paper**, **Folia**, **Purpur**, **Spigot**, and **Bukkit** (`1.20.4` through `26.4.1`). Ships Money, MobCoins, and Gems in one jar with no required dependencies, backed by Java 17 bytecode compiled against the Paper `26.4.1` API.

---

## Highlights & Defaults

| Feature | What It Covers | Default |
|---------|----------------|---------|
| Three Currencies | Money (`$`, 2 decimals, starts at `500.00`), MobCoins (`⛃`, 0 decimals), Gems (`◆`, 0 decimals). Disable any currency to hide its commands. | All three enabled |
| Storage | `SQLITE` (`data.db`), `MYSQL` (HikariCP, `pool-size: 10`), and `FLATFILE` YAML. Live migration via `/economy migrate <from> <to>`. | `SQLITE` |
| Transaction Ledger | Batched audit log in `dze_transactions` (SQLite/MySQL) or `transactions.yml` (FlatFile), backing `/money history`, `supply`, `tax`, and `audit`. | Enabled |
| Shared Banks | Owner/member accounts in `dze_banks` (SQLite/MySQL) or `banks.yml` (FlatFile), exposed through Vault's bank API when Vault is installed. | Disabled (`banks.enabled: false`) |
| Wallet GUI | Configurable 3-row `/wallet` overview linking active currencies, history, and banks. | Enabled |
| Combat Tag & PvP | 15s combat lock (`kill-on-logout: true`). PvP drops take `5%` Money, `2%` MobCoins, `0%` Gems with `$100` minimum protection and world blacklists. | Both enabled |
| Mob Rewards | `neutral`, `easy`, `hard`, `boss`, and `custom` tables (MythicMobs internal names, stripped custom names, `SNOW_GOLEM` alias), `global-multipliers`, kill streaks (`3`/`5`/`10` kills in 10s), and events via `/economy event`. | Rewards & streaks on, events off |
| Rank Multipliers | Optional LuckPerms group mapping with `multiplier-stacking` (`highest`, `multiply`, or `add`, capped at `100x`), tax overrides, cooldown reduction, daily limit boost, combat bypass, and interest. | Uses `default` without LuckPerms |
| Transfer Controls | Payment requests (120s timeout), pair-rate currency conversion (`5%` fee default), optional daily limits, cooldowns, offline sends, and `confirm-threshold`. | Extra limits off |
| Automation & Sync | Timed payouts (`payouts.enabled: false`), async Discord-compatible webhooks (`webhooks.enabled: false`), and Redis pub/sub sync via a built-in RESP client (`sync.enabled: false`). | All three off |
| Backups & Snapshots | `/economy backup` writes a zip archive plus a portable JSON balance snapshot; `/economy restore` loads balances live after a safety snapshot. | Manual / auto-save (`300s`) |
| Messages & Updates | Legacy `&`, `&#RRGGBB` hex, MiniMessage tags, `bedrock.strip-hex`, `messages_es.yml` overlay, and dual-source update checking. | `language: en`, MiniMessage on |

---

## Compatibility & Optional Plugins

| Requirement | Supported |
|-------------|-----------|
| Server Software | Paper, Folia (`folia-supported: true`), Purpur, Spigot, Bukkit |
| Minecraft | `1.20.4` through `26.4.1` (all `26.x` releases) |
| Java | `17+` on `1.20.4`, `21` on `1.20.5` to `1.21.x`, `25` on `26.1+` |

| Optional Plugin | What It Adds |
|-----------------|--------------|
| PlaceholderAPI | `%dz_*%` placeholders with a 5-second Caffeine cache (non-blocking on misses) |
| LuckPerms | Multi-group rank resolution, multipliers, tax overrides, and perks |
| Vault | Exposes shared banks via Vault's bank API |

---

## Quick Start

1. Download `DZEconomy-2.4.0.jar` from the release tab above and drop it into `plugins/`.
2. Start or restart your server once to generate configs and `data.db`.
3. Players can use `/money`, `/mobcoin`, `/gem`, and `/wallet` right away.
4. Edit `config.yml`, `ranks.yml`, and `mob-rewards.yml`, then run `/economy reload`.

---

## Documentation & Support

- **Commands & Permissions**: [Commands Wiki](https://github.com/DemonZ-Development/DZEconomy/wiki/Commands) · [Permissions Wiki](https://github.com/DemonZ-Development/DZEconomy/wiki/Permissions)
- **Configuration & API**: [Configuration Wiki](https://github.com/DemonZ-Development/DZEconomy/wiki/Configuration) · [API Wiki](https://github.com/DemonZ-Development/DZEconomy/wiki/API)
- **Folia & Versions**: [Folia Support](https://github.com/DemonZ-Development/DZEconomy/wiki/Folia-Support) · [Version Coverage](https://github.com/DemonZ-Development/DZEconomy/wiki/Version-Coverage)
- **Also on Modrinth**: [modrinth.com/plugin/dzeconomy](https://modrinth.com/plugin/dzeconomy)
- **Discord**: [discord.gg/GYsTt96ypf](https://discord.gg/GYsTt96ypf) (fastest place for setup help and bug reports)
- **Source & Issues**: [GitHub](https://github.com/DemonZ-Development/DZEconomy) · [Issues](https://github.com/DemonZ-Development/DZEconomy/issues)

Licensed under GNU GPLv3. DZEconomy `2.4.0` by DemonZ Development.

---

## Sponsored By

[![Nexeu Hosting](https://whodoesntloveavatars.s3.fra.databucket.eu/assets/promo.png)](https://nexeu.zip)
