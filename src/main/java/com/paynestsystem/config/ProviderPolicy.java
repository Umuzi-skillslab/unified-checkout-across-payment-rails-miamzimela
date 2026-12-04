package com.paynestsystem.config;

import java.math.BigDecimal;
import java.util.Collections;
import java.util.HashSet;
import java.util.Locale;
import java.util.Set;

/**
 * What one provider will accept: an amount range and the banks it supports.
 * Both ends of the range are inclusive. A null maximum means no upper limit.
 */
public class ProviderPolicy {

    private final String providerName;
    private final BigDecimal minAmount;
    private final BigDecimal maxAmount;
    private final Set<String> supportedBanks;

    public ProviderPolicy(String providerName, BigDecimal minAmount, BigDecimal maxAmount, Set<String> supportedBanks) {
        if (providerName == null || providerName.isBlank()) {
            throw new IllegalArgumentException("Provider name must be provided.");
        }
        if (minAmount == null || minAmount.signum() < 0) {
            throw new IllegalArgumentException("Minimum amount must be zero or more.");
        }
        if (maxAmount != null && maxAmount.compareTo(minAmount) < 0) {
            throw new IllegalArgumentException("Maximum amount cannot be below the minimum.");
        }
        if (supportedBanks == null || supportedBanks.isEmpty()) {
            throw new IllegalArgumentException("A provider must support at least one bank.");
        }

        Set<String> banks = new HashSet<>();
        for (String bank : supportedBanks) {
            String name = normalise(bank);
            if (name.isEmpty()) {
                throw new IllegalArgumentException("Bank names cannot be blank.");
            }
            banks.add(name);
        }

        this.providerName = providerName.trim();
        this.minAmount = minAmount;
        this.maxAmount = maxAmount;
        this.supportedBanks = Collections.unmodifiableSet(banks);
    }

    public boolean acceptsAmount(BigDecimal amount) {
        if (amount == null || amount.compareTo(minAmount) < 0) {
            return false;
        }
        return maxAmount == null || amount.compareTo(maxAmount) <= 0;
    }

    public boolean supportsBank(String bank) {
        String name = normalise(bank);
        return !name.isEmpty() && supportedBanks.contains(name);
    }

    public String getProviderName() {
        return providerName;
    }

    public BigDecimal getMinAmount() {
        return minAmount;
    }

    // Null means this provider has no upper limit
    public BigDecimal getMaxAmount() {
        return maxAmount;
    }

    public Set<String> getSupportedBanks() {
        return supportedBanks;
    }

    // Bank names are compared ignoring case and surrounding spaces
    private static String normalise(String bank) {
        return bank == null ? "" : bank.trim().toUpperCase(Locale.ROOT);
    }
}