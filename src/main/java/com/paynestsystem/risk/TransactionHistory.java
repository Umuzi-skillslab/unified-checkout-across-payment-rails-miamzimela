package com.paynestsystem.risk;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import com.paynestsystem.domain.Transaction;

/**
 * A small in-memory record of earlier attempts, used to spot a bank sending
 * many payments in a short time.
 */
public class TransactionHistory {

    private final List<Transaction> transactions = new ArrayList<>();

    public void record(Transaction transaction) {
        if (transaction == null) {
            throw new IllegalArgumentException("Transaction must be provided.");
        }
        transactions.add(transaction);
    }

    /**
     * Counts attempts from this bank with a timestamp between from and to.
     * Both ends are inclusive, and bank names are compared ignoring case and spaces.
     */
    public int countAttempts(String bank, Instant from, Instant to) {
        String name = normalise(bank);
        int count = 0;
        for (Transaction transaction : transactions) {
            Instant when = transaction.getTimestamp();
            if (normalise(transaction.getBank()).equals(name) && !when.isBefore(from) && !when.isAfter(to)) {
                count++;
            }
        }
        return count;
    }

    public int size() {
        return transactions.size();
    }

    private static String normalise(String bank) {
        return bank == null ? "" : bank.trim().toUpperCase(Locale.ROOT);
    }
}