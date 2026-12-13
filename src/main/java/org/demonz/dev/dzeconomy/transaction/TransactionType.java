package org.demonz.dev.dzeconomy.transaction;

public enum TransactionType {
    PLUGIN,
    API,
    TRANSFER,
    TAX,
    ADMIN_ADD,
    ADMIN_REMOVE,
    ADMIN_SET,
    CONVERT,
    MOB_REWARD,
    INTEREST,
    PAYOUT,
    OFFLINE_PAYMENT,
    BANK_DEPOSIT,
    BANK_WITHDRAW,
    STARTING_BALANCE,
    PURCHASE;

    public boolean isAdministrative() {
        return this == ADMIN_ADD || this == ADMIN_REMOVE || this == ADMIN_SET;
    }
}
