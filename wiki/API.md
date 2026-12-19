![DZEconomy Banner](https://raw.githubusercontent.com/DemonZ-Development/DZEconomy/main/assets/bannerv2-release.webp)

# Developer API

Integrate other plugins with the DZEconomy API v2.4.0.

---

## Overview

DZEconomy exposes a public API for other plugins:

- Query and modify player balances
- Transfer and convert currencies
- Get player rank information
- Format currency values
- Listen to cancellable balance changes and completed transactions
- Read banks, leaderboards, and ledger history through the plugin managers

Every method that modifies a balance is thread-safe and uses per-player locks.

---

## Getting Started

### 1. Add the Dependency

#### Maven (JitPack)

```xml
<repositories>
    <repository>
        <id>jitpack</id>
        <url>https://jitpack.io/</url>
    </repository>
</repositories>

<dependencies>
    <dependency>
        <groupId>com.github.DemonZ-Development</groupId>
        <artifactId>DZEconomy</artifactId>
        <version>2.4.0</version>
        <scope>provided</scope>
    </dependency>
</dependencies>
```

> Note: the project's canonical Maven `groupId` is `org.demonz.dev` (used for direct and Maven Central publication). JitPack serves GitHub builds under `com.github.DemonZ-Development`, which is what the snippet above uses.

#### Gradle (JitPack)

```groovy
repositories {
    maven { url 'https://jitpack.io' }
}

dependencies {
    compileOnly 'com.github.DemonZ-Development:DZEconomy:2.4.0'
}
```

### 2. Declare the Dependency

```yaml
# Hard dependency. Your plugin won't load without DZEconomy.
depend: [DZEconomy]

# Soft dependency. Your plugin loads without it, features degrade.
softdepend: [DZEconomy]
```

### 3. Get the API Instance

```java
import org.demonz.dev.dzeconomy.DZEconomy;
import org.demonz.dev.dzeconomy.api.DZEconomyAPI;
import org.bukkit.Bukkit;

public class MyPlugin extends JavaPlugin {

    private DZEconomyAPI economyAPI;

    @Override
    public void onEnable() {
        DZEconomy dzeconomy = (DZEconomy) Bukkit.getPluginManager().getPlugin("DZEconomy");

        if (dzeconomy == null) {
            getLogger().severe("DZEconomy not found. Economy features disabled.");
            return;
        }

        economyAPI = dzeconomy.getAPI();
        getLogger().info("Hooked DZEconomy API v" + economyAPI.getAPIVersion());
    }
}
```

---

## API Methods

### Balance Operations

```java
double getBalance(@NotNull UUID uuid, @NotNull CurrencyType type);
boolean hasBalance(@NotNull UUID uuid, @NotNull CurrencyType type, double amount);
boolean addCurrency(@NotNull UUID uuid, @NotNull CurrencyType type, double amount);
boolean removeCurrency(@NotNull UUID uuid, @NotNull CurrencyType type, double amount);
boolean setCurrency(@NotNull UUID uuid, @NotNull CurrencyType type, double amount);
```

- `getBalance` returns `0.0` for unknown players.
- `addCurrency` and `removeCurrency` reject negative amounts.
- `removeCurrency` returns `false` when the player does not have enough.

### Transfer and Conversion

```java
boolean transferCurrency(@NotNull UUID from, @NotNull UUID to, @NotNull CurrencyType type, double amount);
boolean convertCurrency(@NotNull UUID uuid, @NotNull CurrencyType from, @NotNull CurrencyType to, double amount);
double getConversionRate(@NotNull CurrencyType from, @NotNull CurrencyType to);
```

- `transferCurrency` is atomic. The sender loses the full amount, the receiver gains the amount minus the transfer tax.
- `convertCurrency` applies the configured conversion rates and fee.
- `getConversionRate` returns `1.0` when both currencies are the same.

### Rank Operations

```java
@Nullable Rank getPlayerRank(@NotNull UUID uuid);
@NotNull List<Rank> getAllRanks();
```

### Formatting

```java
@NotNull String formatCurrency(double amount, @NotNull CurrencyType type);
@NotNull String formatCurrencyShort(double amount);
int getAPIVersion();
```

- `formatCurrency` returns something like `$1,234.56`.
- `formatCurrencyShort` returns compact forms like `1.2K` or `3.4M`.

---

## Events

### BalanceChangeEvent

Fired immediately before a balance mutation is applied. It is **cancellable**, so
plugins can veto shop purchases, payroll, taxes, or any other change.

```java
package org.demonz.dev.dzeconomy.event;

public class BalanceChangeEvent extends Event implements Cancellable {
    UUID getPlayer();
    CurrencyType getCurrency();
    double getOldBalance();
    double getNewBalance();
    double getDelta();          // signed: positive = credit
    TransactionType getReason();

    String getCancelReason();
    void setCancelReason(String reason);
}
```

```java
@EventHandler
public void onBalanceChange(BalanceChangeEvent event) {
    if (event.getReason() == TransactionType.PURCHASE
            && event.getDelta() > 0) {
        event.setCancelled(true);
        event.setCancelReason("Purchases cannot credit balances");
    }
}
```

The event is fired while the per-player lock is held, so the old/new pair is
consistent. Cancelling it makes the originating API call return `false`.

### EconomyTransactionEvent

Fired after a ledger entry is accepted. This is the event shops, Discord
bridges, and analytics plugins should use.

```java
public class EconomyTransactionEvent extends Event {
    TransactionRecord getRecord();
}
```

`TransactionRecord` exposes `getId()`, `getTimestamp()`, `getPlayer()`,
`getCounterparty()`, `getCurrency()`, `getType()`, `getAmount()`,
`getBalanceAfter()`, and `getDetail()`.

```java
@EventHandler
public void onTransaction(EconomyTransactionEvent event) {
    TransactionRecord tx = event.getRecord();
    getLogger().info(tx.getType() + " " + tx.getAmount()
            + " " + tx.getCurrency().getId()
            + " -> " + tx.getBalanceAfter());
}
```

### TransactionType

```java
PLUGIN, API, TRANSFER, TAX,
ADMIN_ADD, ADMIN_REMOVE, ADMIN_SET,
CONVERT, MOB_REWARD, INTEREST, PAYOUT,
OFFLINE_PAYMENT, BANK_DEPOSIT, BANK_WITHDRAW,
STARTING_BALANCE, PURCHASE
```

`TransactionType#isAdministrative()` returns `true` for `ADMIN_ADD`,
`ADMIN_REMOVE`, and `ADMIN_SET`.

---

## Manager APIs

`DZEconomy` exposes its feature managers for plugins that need more than the
basic API. These are stable, but they are not covered by the API version
contract as strictly as `DZEconomyAPI`:

| Getter | Use |
|--------|-----|
| `getTransactionManager()` | History, recent entries, tax totals, purge |
| `getBankManager()` | Bank lookup and bank operations |
| `getLeaderboardManager()` | Cached tops and positions |
| `getPayoutManager()` | Payout status and manual rounds |
| `getWebhookManager()` | Webhook status and test delivery |
| `getMigrationManager()` | Snapshots and backups |
| `getRedisSyncManager()` | Sync status |

### Reading Ledger History

```java
DZEconomy plugin = (DZEconomy) Bukkit.getPluginManager().getPlugin("DZEconomy");

plugin.getTransactionManager()
    .getHistory(player.getUniqueId(), 10, 0)
    .thenAccept(records -> records.forEach(r ->
        getLogger().info(r.getType() + " " + r.getAmount())));
```

All ledger reads return `CompletableFuture` and never block the calling thread.

### Reading Banks

```java
BankManager banks = plugin.getBankManager();
if (banks != null && banks.isEnabled()) {
    Bank bank = banks.getBank("vault");
    if (bank != null) {
        double balance = bank.getBalance();
        boolean member = bank.isMember(player.getUniqueId());
    }
}
```

Banks are stored in `banks.yml` and are also exposed through Vault when enabled.

### Leaderboards

```java
List<Map.Entry<UUID, Double>> top =
    plugin.getLeaderboardManager().getCachedTop(CurrencyType.MONEY);
int position = plugin.getLeaderboardManager()
    .getCachedPosition(player.getUniqueId(), CurrencyType.MONEY);
```

The cache is refreshed in the background. If a value is missing the getter
returns `-1` (or an empty list) and schedules a refresh; it never queries storage
on the calling thread.

---

## CurrencyType Enum

```java
package org.demonz.dev.dzeconomy.currency;

public enum CurrencyType {
    MONEY("money", "Money", "$", 0.0),
    MOBCOIN("mobcoin", "MobCoin", "★", 0.0),
    GEM("gem", "Gem", "◆", 0.0);

    String getId();
    String getDisplayName();
    String getDefaultSymbol();
    double getDefaultBalance();

    static CurrencyType fromString(String name);
}
```

`fromString` accepts plurals and aliases, and ignores spaces, dashes, and underscores:

- `MONEY`: `money`, `cash`, `dollars`, `balance`
- `MOBCOIN`: `mobcoin`, `mobcoins`
- `GEM`: `gem`, `gems`

It returns `null` for unknown input.

---

## Rank Class

```java
package org.demonz.dev.dzeconomy.rank;

public class Rank {
    String getName();
    String getDisplayName();
    int getPriority();
    double getMultiplier(String currencyKey);
    RankCurrencySettings getCurrencySettings(String currencyKey);
    Map<String, RankCurrencySettings> getAllCurrencySettings();
}
```

---

## Code Examples

### Check if a Player Can Afford Something

```java
public boolean canAfford(Player player, double price) {
    return economyAPI.hasBalance(player.getUniqueId(), CurrencyType.MONEY, price);
}
```

### Deduct Money for a Purchase

```java
public boolean processPurchase(Player player, double price) {
    UUID uuid = player.getUniqueId();

    if (!economyAPI.hasBalance(uuid, CurrencyType.MONEY, price)) {
        player.sendMessage(ChatColor.RED + "You can't afford this!");
        return false;
    }

    boolean success = economyAPI.removeCurrency(uuid, CurrencyType.MONEY, price);
    if (success) {
        player.sendMessage(ChatColor.GREEN + "Purchase complete.");
    }
    return success;
}
```

### Give MobCoins as a Reward

```java
public void rewardMobCoins(Player player, int amount) {
    economyAPI.addCurrency(player.getUniqueId(), CurrencyType.MOBCOIN, amount);
    player.sendMessage(ChatColor.GREEN + "+" + amount + " MobCoins!");
}
```

### Transfer Between Players

```java
public boolean payPlayer(Player sender, Player receiver, double amount) {
    boolean success = economyAPI.transferCurrency(
        sender.getUniqueId(),
        receiver.getUniqueId(),
        CurrencyType.MONEY,
        amount
    );

    if (success) {
        sender.sendMessage(ChatColor.GREEN + "Sent $" + amount + " to " + receiver.getName());
    } else {
        sender.sendMessage(ChatColor.RED + "Transfer failed. Check the balance.");
    }
    return success;
}
```

### Get a Player's Rank

```java
public void showRankInfo(Player player) {
    Rank rank = economyAPI.getPlayerRank(player.getUniqueId());
    if (rank != null) {
        player.sendMessage("Your rank: " + rank.getDisplayName());
        player.sendMessage("Money multiplier: " + rank.getMultiplier("money"));
    }
}
```

### Convert Currencies

```java
public void convertMoneyToGems(Player player, double moneyAmount) {
    double rate = economyAPI.getConversionRate(CurrencyType.MONEY, CurrencyType.GEM);
    boolean success = economyAPI.convertCurrency(
        player.getUniqueId(),
        CurrencyType.MONEY,
        CurrencyType.GEM,
        moneyAmount
    );

    if (success) {
        player.sendMessage("Converted $" + moneyAmount + " to " + (moneyAmount * rate) + " Gems!");
    } else {
        player.sendMessage("Conversion failed. Check your balance.");
    }
}
```

### Format Currency

```java
public void showBalance(Player player) {
    double money = economyAPI.getBalance(player.getUniqueId(), CurrencyType.MONEY);
    player.sendMessage("Balance: " + economyAPI.formatCurrency(money, CurrencyType.MONEY));
    player.sendMessage("Short: " + economyAPI.formatCurrencyShort(money));
}
```

---

## Best Practices

### Always Check for Null

```java
DZEconomy dzeconomy = (DZEconomy) Bukkit.getPluginManager().getPlugin("DZEconomy");
if (dzeconomy == null) {
    return;
}
DZEconomyAPI api = dzeconomy.getAPI();
```

### Prefer Soft Dependencies

```yaml
softdepend: [DZEconomy]
```

Your plugin keeps working when DZEconomy is absent, just without economy features.

### Validate User Input with fromString

```java
CurrencyType type = CurrencyType.fromString(userInput);
if (type == null) {
    sender.sendMessage("Unknown currency type!");
    return;
}
```

### Mind the Thread

Balance methods are thread-safe. Bukkit calls like `player.sendMessage()` are not, so schedule them on the right thread. On Folia, use the entity or region schedulers; on regular Bukkit, use the main thread.

---

## API Versioning

| API Version | Plugin Version | Notes |
|-------------|----------------|-------|
| 2 | 2.0.0 – 2.4.0 | Initial public API; 2.4.0 adds events and manager access without bumping the API version |

Check it at runtime if you rely on newer features:

```java
int version = economyAPI.getAPIVersion();
if (version < 2) {
    getLogger().warning("Unsupported DZEconomy API version: " + version);
}
```

---

<p align="center">
  See the <a href="https://github.com/DemonZ-Development/DZEconomy">GitHub repository</a> for the latest API source code.
</p>

---
### Quick Links
[**DZEconomy GitHub**](https://github.com/DemonZ-Development/DZEconomy) • [**Discord Support**](https://discord.com/invite/GYsTt96ypf) • [**Wiki Home**](https://github.com/DemonZ-Development/DZEconomy/wiki/Home)

*Developed by **[DemonZ Development](https://github.com/DemonZ-Development)***