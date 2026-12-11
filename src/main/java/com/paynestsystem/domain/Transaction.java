package com.paynestsystem.domain;

import java.math.BigDecimal;
import java.time.Instant;

/**
 * A payment attempt that gets routed and risk-scored: an exact amount,
 * the bank it is for, and when it happened.
 */
public class Transaction {

    private final BigDecimal amount;
    private final String bank;
    private final Instant timestamp;

    public Transaction(BigDecimal amount, String bank, Instant timestamp) {
        if (amount == null || amount.signum() <= 0) {
            throw new IllegalArgumentException("Amount must be greater than zero.");
        }
        if (amount.stripTrailingZeros().scale() > 2) {
            throw new IllegalArgumentException("Amount cannot have fractions of a cent.");
        }
        if (bank == null || bank.isBlank()) {
            throw new IllegalArgumentException("Bank must be provided.");
        }
        if (timestamp == null) {
            throw new IllegalArgumentException("Timestamp must be provided.");
        }
        this.amount = amount.setScale(2);
        this.bank = bank.trim();
        this.timestamp = timestamp;
    }

    // Convenience constructor, accepts a plain string e.g. "849.99"
    public Transaction(String amount, String bank, Instant timestamp) {
        this(new BigDecimal(amount), bank, timestamp);
    }

    public BigDecimal getAmount() {
        return amount;
    }

    public String getBank() {
        return bank;
    }

    public Instant getTimestamp() {
        return timestamp;
    }

    @Override
    public String toString() {
        return "Transaction[amount=R" + amount + ", bank=" + bank + ", at=" + timestamp + "]";
    }
}