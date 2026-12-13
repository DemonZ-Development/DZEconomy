package org.demonz.dev.dzeconomy.transaction;

import org.demonz.dev.dzeconomy.currency.CurrencyType;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.UUID;

public final class TransactionRecord {

    private final String id;
    private final long timestamp;
    private final UUID player;
    private final UUID counterparty;
    private final CurrencyType currency;
    private final TransactionType type;
    private final double amount;
    private final double balanceAfter;
    private final String detail;

    public TransactionRecord(@NotNull String id,
                             long timestamp,
                             @NotNull UUID player,
                             @Nullable UUID counterparty,
                             @NotNull CurrencyType currency,
                             @NotNull TransactionType type,
                             double amount,
                             double balanceAfter,
                             @Nullable String detail) {
        this.id = id;
        this.timestamp = timestamp;
        this.player = player;
        this.counterparty = counterparty;
        this.currency = currency;
        this.type = type;
        this.amount = amount;
        this.balanceAfter = balanceAfter;
        this.detail = detail == null ? "" : detail;
    }

    public static TransactionRecord create(@NotNull UUID player,
                                           @Nullable UUID counterparty,
                                           @NotNull CurrencyType currency,
                                           @NotNull TransactionType type,
                                           double amount,
                                           double balanceAfter,
                                           @Nullable String detail) {
        return new TransactionRecord(UUID.randomUUID().toString(), System.currentTimeMillis(),
                player, counterparty, currency, type, amount, balanceAfter, detail);
    }

    public @NotNull String getId() {
        return id;
    }

    public long getTimestamp() {
        return timestamp;
    }

    public @NotNull UUID getPlayer() {
        return player;
    }

    public @Nullable UUID getCounterparty() {
        return counterparty;
    }

    public @NotNull CurrencyType getCurrency() {
        return currency;
    }

    public @NotNull TransactionType getType() {
        return type;
    }

    public double getAmount() {
        return amount;
    }

    public double getBalanceAfter() {
        return balanceAfter;
    }

    public @NotNull String getDetail() {
        return detail;
    }
}
