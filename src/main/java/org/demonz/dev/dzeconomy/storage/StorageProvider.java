package org.demonz.dev.dzeconomy.storage;

import org.demonz.dev.dzeconomy.bank.Bank;
import org.demonz.dev.dzeconomy.data.PlayerData;
import org.demonz.dev.dzeconomy.transaction.TransactionRecord;

import java.util.Collection;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.UUID;

public interface StorageProvider {
    boolean initialize();
    PlayerData loadPlayerData(UUID uuid);

    boolean savePlayerData(PlayerData data);
    boolean playerDataExists(UUID uuid);
    default Boolean checkPlayerDataExists(UUID uuid) {
        return playerDataExists(uuid);
    }
    void deletePlayerData(UUID uuid);
    List<UUID> getAllPlayerUUIDs();
    void close();

    default void checkpoint() {
    }

    default List<Map.Entry<UUID, Double>> getTopBalances(String currencyKey, int limit) {
        return Collections.emptyList();
    }

    /**
     * Sums one currency across all known accounts.
     *
     * @return the total, or {@code null} if the backend cannot answer
     */
    default Double getTotalBalance(String currencyKey) {
        return null;
    }

    default void logTransactions(Collection<TransactionRecord> records) {
        for (TransactionRecord record : records) {
            logTransaction(record);
        }
    }

    default void logTransaction(TransactionRecord record) {
    }

    default List<TransactionRecord> getTransactions(UUID player, int limit, int offset) {
        return Collections.emptyList();
    }

    default List<TransactionRecord> getRecentTransactions(int limit) {
        return Collections.emptyList();
    }

    default long getTransactionCount(UUID player) {
        return 0L;
    }

    default double getTaxCollected(String currencyKey) {
        return 0.0;
    }

    default int purgeTransactions(long beforeTimestamp) {
        return 0;
    }

    default boolean supportsBanks() {
        return false;
    }

    default List<Bank> loadBanks() {
        return Collections.emptyList();
    }

    default boolean saveBanks(Collection<Bank> banks) {
        return false;
    }

    default boolean saveBank(Bank bank) {
        return false;
    }

    default boolean deleteBank(String bankKey) {
        return false;
    }

    default void shutdown() {
        close();
    }
}
