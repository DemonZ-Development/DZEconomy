# Quick Start Guide - DZEconomy

Welcome to DZEconomy! This guide will help you get started quickly.

---

## 📦 Step 1: Installation

1. **Download** the latest DZEconomy JAR file
2. **Stop** your server
3. **Install dependencies**:
   - Download [LuckPerms](https://luckperms.net/) (Optional but recommended)
   - Download [PlaceholderAPI](https://www.spigotmc.org/resources/6245/) (Optional but recommended)
4. **Place** all JARs in your `plugins` folder
5. **Start** your server

---

## ⚙️ Step 2: Basic Configuration

After first startup, configure these files in `plugins/DZEconomy/`:

### **config.yml**
Set your preferred storage type:
```yaml
storage:
  type: SQLITE  # SQLITE or MYSQL
```
The FlatFile backend (`transactions.yml`, player data files) is also available for
small servers and migrations; see the Storage wiki page.

### **ranks.yml**
Create your custom ranks to match your LuckPerms groups (top-level keys):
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

**Important:** Make sure rank names in `ranks.yml` match your LuckPerms group names!

---

## 🎮 Step 3: Test Basic Commands

Try these commands in-game:

```
/money balance           - Check your balance
/money send Steve 1000   - Send $1000 to Steve
/money history           - View recent transactions
/money wallet            - Open the wallet GUI
/mobcoin balance         - Check MobCoins
/gem balance            - Check Gems
/bank create vault       - Create a shared bank (enable banks first)
/economy convert Steve money gem 10000  - Convert currencies for a player
```

---

## 🔑 Step 4: Set Up Permissions

### **For Regular Players:**
Currency balance, send, request, accept, deny, and top permissions default to `true`; no extra permission grant is needed.

### **For VIP/Donor Ranks:**
Grant all currency permissions:
```
dzeconomy.money.*
dzeconomy.mobcoin.*
dzeconomy.gem.*
dzeconomy.admin.convert
```

### **For Staff:**
Grant admin permissions:
```
dzeconomy.admin.*
```

Example LuckPerms commands:
```
/lp group default permission set dzeconomy.money.balance true
/lp group default permission set dzeconomy.money.* true
/lp group admin permission set dzeconomy.admin.* true
```

---

## 🎯 Step 5: Customize Your Economy

### **Adjust Starting Balances**
In `config.yml`:
```yaml
currencies:
  money:
    starting-balance: 50000.00  # New players get $50,000
  mobcoin:
    starting-balance: 500.00    # New players get 500 MC
  gem:
    starting-balance: 5.00      # New players get 5 Gems
```

### **Configure Exchange Rates**
In `config.yml`:
```yaml
conversion:
  rates:
    gem-to-mobcoin: 100.0      # 1 Gem = 100 MobCoins
    gem-to-money: 10000.0      # 1 Gem = $10,000
    mobcoin-to-money: 100.0    # 1 MobCoin = $100
```

### **Enable/Disable PVP Transfers**
In `config.yml`:
```yaml
pvp:
  enabled: true
  loss-percent:
    money: 5.0
    mobcoin: 2.0
    gem: 0.0
```

---

## 💡 Step 6: Optional Enhancements

### **PlaceholderAPI Setup**
If you installed PlaceholderAPI, use these placeholders in other plugins:

- `%dz_money%` - Player's Money balance
- `%dz_money_short%` - Compact Money balance (1.5K)
- `%dz_mobcoin%` - Player's MobCoins
- `%dz_gem%` - Player's Gems
- `%dz_networth%` - Combined net worth
- `%dz_bank_balance%` - Total bank balance
- `%dz_bank_count%` - Number of banks you belong to
- `%dz_transactions%` - Transaction count
- `%dz_rank%` - Player's rank name
- `%dz_top_money_1%` - Leaderboard value; add `_name` or `_short`
- `%dz_money_position%` - Your Money leaderboard position

### **Transaction History**
History is on by default. Tune it under `transactions` in `config.yml`, and use
`/economy tax`, `/economy supply`, and `/economy audit` for reports.

### **Banks and Wallet**
Enable shared accounts and the GUI:
```yaml
banks:
  enabled: true
  currency: money

wallet:
  enabled: true
```

### **Payouts, Webhooks, and Sync**
```yaml
payouts:
  enabled: true
  interval-minutes: 60
  amount: 100

webhooks:
  enabled: false
  url: "https://discord.com/api/webhooks/..."

sync:
  enabled: false
  redis:
    host: 127.0.0.1
    port: 6379
```

### **Backups and Restore**
`/economy backup` writes a full zip plus a portable JSON balance snapshot.
Restore one live with `/economy restore list` then
`/economy restore economy_<timestamp>.json`.

### **Customize Messages**
Edit `messages.yml` to change all messages, colors, and formats. Set
`language: es` to load the bundled `messages_es.yml` example, or create your own
`messages_<code>.yml` overlay. MiniMessage tags are supported when Adventure is
present.

### **Adjust Mob Rewards**
Edit `mob-rewards.yml` to change which mobs give rewards and how much.

---

## 🔄 Step 7: Reload Configuration

After making changes, reload the plugin:
```
/economy reload
```

---

## 📊 Common Configurations

### **High-Economy Server (Inflated)**
```yaml
currencies:
  money:
    starting-balance: 1000000.00
conversion:
  rates:
    gem-to-money: 100000.0
    mobcoin-to-money: 1000.0
```

### **Low-Economy Server (Deflated)**
```yaml
currencies:
  money:
    starting-balance: 1000.00
conversion:
  rates:
    gem-to-money: 1000.0
    mobcoin-to-money: 10.0
```

### **Competitive Server (Harsh)**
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
    money: 25.0  # Lose 25% of Money on PVP death
  minimum-balance:
    money: 100.0
```

### **Casual Server (Friendly)**
```yaml
default:
  currencies:
    money:
      transfer-tax: 0.01
  perks:
    increased-daily-limit: false
pvp:
  enabled: false  # Keep currency on death
```

---

## 🛠️ Advanced: MySQL Setup

For large servers or networks, use MySQL:

1. **Create Database:**
```sql
CREATE DATABASE dzeconomy;
CREATE USER 'dzeconomy'@'localhost' IDENTIFIED BY 'yourpassword';
GRANT ALL PRIVILEGES ON dzeconomy.* TO 'dzeconomy'@'localhost';
FLUSH PRIVILEGES;
```

2. **Configure in config.yml:**
```yaml
storage:
  type: MYSQL
  mysql:
    host: "localhost"
    port: 3306
    database: "dzeconomy"
    username: "dzeconomy"
    password: "yourpassword"
```

3. **Restart server** - Tables will be created automatically

---

## ❓ Troubleshooting

### **Players can't send currency**
- Check they have the `dzeconomy.money.send` permission
- Check they haven't hit their daily limit
- Check they're not on cooldown
- Check they have enough balance + tax

### **Ranks not working**
- Ensure rank names in `ranks.yml` match LuckPerms groups exactly (case-sensitive)
- Run `/economy reload` after changing ranks.yml
- Check LuckPerms with `/lp user <player> info`

### **Mob rewards not working**
- Check `mob-rewards.yml` has the mob listed
- Ensure player killed the mob (not environment)
- Check if mob category is enabled

### **Request GUI not opening**
- Payment requests are accepted/denied with `/money accept <player>` and `/money deny <player>`
- GUI-based request handling was removed in 2.1.3; use the commands instead
- Confirm the requesting player is online and has not already timed out

---

## 📚 Need More Help?

- Read the full **README.md** for detailed documentation
- Check **API_EXAMPLE.java** if you're a developer
- Contact: DemonZ Development
- Website: [demonzdevelopment.online](https://demonzdevelopment.online)
- GitHub: [github.com/DemonZ-Development/DZEconomy](https://github.com/DemonZ-Development/DZEconomy)

---

**Enjoy DZEconomy! 🚀**