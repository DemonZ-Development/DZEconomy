package org.demonz.dev.dzeconomy.event;

import org.bukkit.Bukkit;
import org.bukkit.event.Event;
import org.bukkit.event.HandlerList;
import org.demonz.dev.dzeconomy.transaction.TransactionRecord;
import org.jetbrains.annotations.NotNull;

public class EconomyTransactionEvent extends Event {

    private static final HandlerList HANDLERS = new HandlerList();

    private final TransactionRecord record;

    public EconomyTransactionEvent(@NotNull TransactionRecord record) {
        super(!Bukkit.isPrimaryThread());
        this.record = record;
    }

    public @NotNull TransactionRecord getRecord() {
        return record;
    }

    @Override
    public @NotNull HandlerList getHandlers() {
        return HANDLERS;
    }

    public static @NotNull HandlerList getHandlerList() {
        return HANDLERS;
    }
}
