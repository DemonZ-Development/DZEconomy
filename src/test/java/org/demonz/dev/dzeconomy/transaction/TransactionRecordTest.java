package org.demonz.dev.dzeconomy.transaction;

import org.demonz.dev.dzeconomy.currency.CurrencyType;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

class TransactionRecordTest {

    @Test
    @DisplayName("create fills id, timestamp, and all supplied fields")
    void createFillsFields() {
        UUID player = UUID.randomUUID();
        UUID counterparty = UUID.randomUUID();
        long before = System.currentTimeMillis();

        TransactionRecord entry = TransactionRecord.create(
                player, counterparty, CurrencyType.MONEY, TransactionType.TRANSFER,
                -25.5, 74.5, "to Steve");

        long after = System.currentTimeMillis();

        assertThat(entry.getId()).isNotBlank();
        assertThat(entry.getTimestamp()).isBetween(before, after);
        assertThat(entry.getPlayer()).isEqualTo(player);
        assertThat(entry.getCounterparty()).isEqualTo(counterparty);
        assertThat(entry.getCurrency()).isEqualTo(CurrencyType.MONEY);
        assertThat(entry.getType()).isEqualTo(TransactionType.TRANSFER);
        assertThat(entry.getAmount()).isEqualTo(-25.5);
        assertThat(entry.getBalanceAfter()).isEqualTo(74.5);
        assertThat(entry.getDetail()).isEqualTo("to Steve");
    }

    @Test
    @DisplayName("A null detail becomes an empty string and counterparty stays null")
    void nullFieldsAreSafe() {
        TransactionRecord entry = TransactionRecord.create(
                UUID.randomUUID(), null, CurrencyType.GEM, TransactionType.ADMIN_ADD,
                5.0, 5.0, null);

        assertThat(entry.getCounterparty()).isNull();
        assertThat(entry.getDetail()).isEmpty();
    }

    @Test
    @DisplayName("Administrative transaction types are identified")
    void administrativeTypes() {
        assertThat(TransactionType.ADMIN_ADD.isAdministrative()).isTrue();
        assertThat(TransactionType.ADMIN_REMOVE.isAdministrative()).isTrue();
        assertThat(TransactionType.ADMIN_SET.isAdministrative()).isTrue();

        assertThat(TransactionType.TRANSFER.isAdministrative()).isFalse();
        assertThat(TransactionType.TAX.isAdministrative()).isFalse();
        assertThat(TransactionType.PAYOUT.isAdministrative()).isFalse();
        assertThat(TransactionType.BANK_DEPOSIT.isAdministrative()).isFalse();
    }
}
