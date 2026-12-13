package org.demonz.dev.dzeconomy.bank;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.Set;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

class BankTest {

    @Test
    @DisplayName("Constructor adds the owner as a member and clamps negative balances")
    void constructorAddsOwnerAndClampsBalance() {
        UUID owner = UUID.randomUUID();
        Bank bank = new Bank("Vault", owner, -50.0, 1234L, Set.of());

        assertThat(bank.getName()).isEqualTo("Vault");
        assertThat(bank.getKey()).isEqualTo("vault");
        assertThat(bank.getOwner()).isEqualTo(owner);
        assertThat(bank.getBalance()).isZero();
        assertThat(bank.getCreatedAt()).isEqualTo(1234L);
        assertThat(bank.isMember(owner)).isTrue();
        assertThat(bank.isOwner(owner)).isTrue();
    }

    @Test
    @DisplayName("Members can be added and removed, but the owner cannot be removed")
    void memberManagement() {
        UUID owner = UUID.randomUUID();
        UUID member = UUID.randomUUID();
        Bank bank = new Bank("Shared", owner, 0.0, 0L, Set.of());

        assertThat(bank.addMember(member)).isTrue();
        assertThat(bank.isMember(member)).isTrue();
        assertThat(bank.getMembers()).containsExactly(owner, member);

        assertThat(bank.removeMember(owner)).isFalse();
        assertThat(bank.isMember(owner)).isTrue();

        assertThat(bank.removeMember(member)).isTrue();
        assertThat(bank.isMember(member)).isFalse();
    }

    @Test
    @DisplayName("Set balance never stores a negative value")
    void setBalanceClampsNegativeValues() {
        Bank bank = new Bank("Vault", UUID.randomUUID(), 10.0, 0L, Set.of());

        bank.setBalance(42.5);
        assertThat(bank.getBalance()).isEqualTo(42.5);

        bank.setBalance(-1.0);
        assertThat(bank.getBalance()).isZero();
    }

    @Test
    @DisplayName("Member set is unmodifiable")
    void memberSetIsUnmodifiable() {
        Bank bank = new Bank("Vault", UUID.randomUUID(), 0.0, 0L, Set.of());

        assertThat(bank.getMembers()).isUnmodifiable();
    }
}
