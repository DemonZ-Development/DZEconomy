[![DZEconomy](https://raw.githubusercontent.com/DemonZ-Development/DZEconomy/main/assets/bannerv2-release.webp)](https://demonz.org)

# DZEconomy Quick Start

This guide walks through installing DZEconomy `2.4.0`, configuring the core files, and checking common setups.

---

## 1. Install

1. Download `DZEconomy-2.4.0.jar` from [demonz.org](https://demonz.org) or [GitHub Releases](https://github.com/DemonZ-Development/DZEconomy/releases).
2. Stop the server.
3. Optional: add [LuckPerms](https://luckperms.net/), [PlaceholderAPI](https://www.spigotmc.org/resources/6245/), or Vault.
4. Put the jars in `plugins/` and start the server once.

Java notes:
- Minecraft `1.20.4`: Java `17+`
- Minecraft `1.20.5` to `1.21.x`: Java `21`
- Minecraft `26.1` to `26.4.1`: Java `25`

Folia is detected automatically (`folia-supported: true`).

---

## 2. Core Configuration

After first boot, edit the generated files in `plugins/DZEconomy/`.

### `config.yml`

SQLite is the default backend (`data.db`). Switch to `MYSQL` for networks or `FLATFILE` for YAML storage:

```yaml
storage:
  type: SQLITE
  sqlite:
    file: data.db
```

### `ranks.yml`

Top-level keys match LuckPerms group names (case-insensitive). Players without LuckPerms use `default`.

```yaml
member:
  display-name: "&7Member"
  priority: 0
  multipliers:
    money: 1.0
    mobcoin: 1.0
    gem: 1.0
  currencies:
    money:
      transfer-tax: 0.05
  perks:
    reduced-cooldown: true
    cooldown-reduction: 0.5

vip:
  display-name: "&6VIP"
  priority: 10
  multipliers:
    money: 1.5
    mobcoin: 2.0
    gem: 1.5
  currencies:
    money:
      transfer-tax: 0.02
```

Use `multiplier-stacking` (`highest`, `multiply`, or `add`, capped at `100x`) when a player belongs to multiple groups.

---

## 3. Smoke-Test Commands

Run these in-game to confirm everything responds:

```text
/money balance
/money send Steve 100
/money history
/money wallet
/mobcoin balance
/gem balance
/bank create vault
/economy event list
/economy convert Steve money gem 100
```

Note: `/bank` commands require `banks.enabled: true` in `config.yml`.

---

## 4. Permissions

Basic player permissions (`balance`, `send`, `request`, `accept`, `deny`, `top`, `history`, `wallet`) default to `true`. Admin nodes sit under `dzeconomy.admin` (default `op`).

Example LuckPerms grants:

```text
/lp group default permission set dzeconomy.money.balance true
/lp group vip permission set dzeconomy.admin.convert true
/lp group admin permission set dzeconomy.admin true
```

See the [Permissions Wiki](https://github.com/DemonZ-Development/DZEconomy/wiki/Permissions) for the full node list.

---

## 5. Common Tweaks

### Starting Balances (Example Override)

Defaults are `500.00` Money, `0` MobCoins, and `0` Gems. Override them under `currencies` in `config.yml`:

```yaml
currencies:
  money:
    starting-balance: 5000.00
  mobcoin:
    starting-balance: 100
  gem:
    starting-balance: 5
```

### Exchange Rates

```yaml
conversion:
  fee-percent: 5.0
  rates:
    money-to-mobcoin: 10.0
    money-to-gem: 100.0
    mobcoin-to-money: 0.1
    gem-to-money: 0.01
```

### PvP Loss

```yaml
pvp:
  enabled: true
  loss-percent:
    money: 5.0
    mobcoin: 2.0
    gem: 0.0
  minimum-balance:
    money: 100.0
```

---

## 6. Optional Features

- **PlaceholderAPI**: Registers under `%dz_*%` with a 5-second cache (`%dz_money%`, `%dz_money_short%`, `%dz_mobcoin%`, `%dz_gem%`, `%dz_networth%`, `%dz_bank_balance%`, `%dz_bank_count%`, `%dz_transactions%`, `%dz_rank%`, `%dz_top_money_1%`, `%dz_money_position%`).
- **Transaction ledger**: Enabled by default (`dze_transactions` on SQLite/MySQL, `transactions.yml` on FlatFile). Staff reports: `/economy supply`, `/economy tax`, `/economy audit`, `/economy purge`.
- **Shared banks**: Off by default (`banks.enabled: false`). Stored in `dze_banks` on SQLite/MySQL or `banks.yml` on FlatFile; exposed to Vault when Vault is installed.
- **Payouts, webhooks, Redis sync**: All off by default (`payouts.enabled`, `webhooks.enabled`, `sync.enabled`).
- **Mob rewards & events**: Configured in `mob-rewards.yml`. Kill streaks (`3`/`5`/`10` kills in 10s) and `global-multipliers` are on; `events` (`weekend`, `night`, `custom-events`) start off and toggle via `/economy event <start|stop|list|status> [name]`.
- **Backups & snapshots**: `/economy backup` writes a zip archive plus a JSON balance snapshot. Restore live with `/economy restore list` then `/economy restore <file>`.
- **Messages & overlays**: Edit `messages.yml`, use `&` codes, `&#RRGGBB` hex, or MiniMessage tags. Set `language: es` to use the bundled `messages_es.yml` example, or enable `bedrock.strip-hex` for Bedrock clients.

```yaml
banks:
  enabled: true
  currency: money

payouts:
  enabled: false
  interval-minutes: 60
  amount: 100

webhooks:
  enabled: false
  url: "https://discord.com/api/webhooks/YOUR_WEBHOOK"

sync:
  enabled: false
  redis:
    host: 127.0.0.1
    port: 6379
```

---

## 7. Reload

Apply config edits without restarting:

```text
/economy reload
```

---

## 8. Economy Presets

### High-Value Economy
```yaml
currencies:
  money:
    starting-balance: 1000000.00
conversion:
  rates:
    gem-to-money: 100000.0
    mobcoin-to-money: 1000.0
```

### Low-Value Economy
```yaml
currencies:
  money:
    starting-balance: 1000.00
conversion:
  rates:
    gem-to-money: 1000.0
    mobcoin-to-money: 10.0
```

### Competitive PvP
```yaml
default:
  currencies:
    money:
      transfer-tax: 0.10
  perks:
    interest:
      enabled: false
pvp:
  enabled: true
  loss-percent:
    money: 25.0
  minimum-balance:
    money: 100.0
```

### Casual Server
```yaml
default:
  currencies:
    money:
      transfer-tax: 0.01
  perks:
    increased-daily-limit: false
pvp:
  enabled: false
```

---

## 9. MySQL Setup

1. Create the database and user:
```sql
CREATE DATABASE dzeconomy;
CREATE USER 'dzeconomy'@'localhost' IDENTIFIED BY 'yourpassword';
GRANT ALL PRIVILEGES ON dzeconomy.* TO 'dzeconomy'@'localhost';
FLUSH PRIVILEGES;
```

2. Update `config.yml`:
```yaml
storage:
  type: MYSQL
  mysql:
    host: "localhost"
    port: 3306
    database: "dzeconomy"
    username: "dzeconomy"
    password: "yourpassword"
    use-ssl: false
    pool-size: 10
```

3. Restart the server or run `/economy migrate sqlite mysql` from an existing SQLite setup.

---

## Troubleshooting

- **Players cannot send currency**: Check `dzeconomy.money.send`, daily limit, cooldown, combat tag, and balance plus tax.
- **Ranks not applying**: Confirm LuckPerms is enabled, group keys match `ranks.yml`, and run `/economy reload`.
- **Mob rewards not paying**: Confirm the mob exists in `mob-rewards.yml`, the kill came from a player (or adjust `require-player-kill`), and check spawner/spawn-egg filters and world lists.
- **Payment requests**: Accept or deny via `/money accept <player>` and `/money deny <player>`.

---

## Links

- **Website**: [demonz.org](https://demonz.org)
- **Wiki**: [github.com/DemonZ-Development/DZEconomy/wiki](https://github.com/DemonZ-Development/DZEconomy/wiki)
- **Discord**: [discord.gg/GYsTt96ypf](https://discord.gg/GYsTt96ypf)
- **GitHub**: [github.com/DemonZ-Development/DZEconomy](https://github.com/DemonZ-Development/DZEconomy)

---

## Sponsored By

[![Nexeu Hosting](https://whodoesntloveavatars.s3.fra.databucket.eu/assets/promo.png)](https://nexeu.zip)
