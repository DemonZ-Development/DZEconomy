package org.demonz.dev.dzeconomy.event;

import org.bukkit.Bukkit;
import org.bukkit.event.Cancellable;
import org.bukkit.event.Event;
import org.bukkit.event.HandlerList;
import org.demonz.dev.dzeconomy.currency.CurrencyType;
import org.demonz.dev.dzeconomy.transaction.TransactionType;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.UUID;

public class BalanceChangeEvent extends Event implements Cancellable {

    private static final HandlerList HANDLERS = new HandlerList();

    private final UUID player;
    private final CurrencyType currency;
    private final double oldBalance;
    private final double newBalance;
    private final double delta;
    private final TransactionType reason;

    private boolean cancelled;
    private String cancelReason;

    public BalanceChangeEvent(@NotNull UUID player,
                              @NotNull CurrencyType currency,
                              double oldBalance,
                              double newBalance,
                              double delta,
                              @NotNull TransactionType reason) {
        super(!Bukkit.isPrimaryThread());
        this.player = player;
        this.currency = currency;
        this.oldBalance = oldBalance;
        this.newBalance = newBalance;
        this.delta = delta;
        this.reason = reason;
    }

    public @NotNull UUID getPlayer() {
        return player;
    }

    public @NotNull CurrencyType getCurrency() {
        return currency;
    }

    public double getOldBalance() {
        return oldBalance;
    }

    public double getNewBalance() {
        return newBalance;
    }

    public double getDelta() {
        return delta;
    }

    public @NotNull TransactionType getReason() {
        return reason;
    }

    public @Nullable String getCancelReason() {
        return cancelReason;
    }

    public void setCancelReason(@Nullable String cancelReason) {
        this.cancelReason = cancelReason;
    }

    @Override
    public boolean isCancelled() {
        return cancelled;
    }

    @Override
    public void setCancelled(boolean cancel) {
        this.cancelled = cancel;
    }

    @Override
    public @NotNull HandlerList getHandlers() {
        return HANDLERS;
    }

    public static @NotNull HandlerList getHandlerList() {
        return HANDLERS;
    }
}
