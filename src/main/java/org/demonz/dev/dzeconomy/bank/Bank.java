package org.demonz.dev.dzeconomy.bank;

import org.jetbrains.annotations.NotNull;

import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.Set;
import java.util.UUID;

public class Bank {

    private final String name;
    private final UUID owner;
    private final Set<UUID> members = new LinkedHashSet<>();
    private final long createdAt;
    private double balance;

    public Bank(@NotNull String name, @NotNull UUID owner, double balance, long createdAt, Set<UUID> members) {
        this.name = name;
        this.owner = owner;
        this.balance = Math.max(0.0, balance);
        this.createdAt = createdAt;
        if (members != null) {
            this.members.addAll(members);
        }
        this.members.add(owner);
    }

    public @NotNull String getName() {
        return name;
    }

    public @NotNull String getKey() {
        return name.toLowerCase(java.util.Locale.ROOT);
    }

    public @NotNull UUID getOwner() {
        return owner;
    }

    public @NotNull Set<UUID> getMembers() {
        return Collections.unmodifiableSet(members);
    }

    public long getCreatedAt() {
        return createdAt;
    }

    public double getBalance() {
        return balance;
    }

    public void setBalance(double balance) {
        this.balance = Math.max(0.0, balance);
    }

    public boolean isOwner(UUID uuid) {
        return owner.equals(uuid);
    }

    public boolean isMember(UUID uuid) {
        return members.contains(uuid) || isOwner(uuid);
    }

    public boolean addMember(UUID uuid) {
        return members.add(uuid);
    }

    public boolean removeMember(UUID uuid) {
        if (isOwner(uuid)) return false;
        return members.remove(uuid);
    }
}
