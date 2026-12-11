package com.paynestsystem.config;

import java.math.BigDecimal;
import java.util.Collections;
import java.util.HashSet;
import java.util.Locale;
import java.util.Set;

/**
 * What one provider will accept. A provider has two amount ranges: the primary range,
 * where it is the preferred choice, and the fallback range, the wider range it can still
 * process when it is used as a backup.
 *
 * The fallback range always covers the primary range, so anything a provider prefers it
 * can also process. Both ends of each range are inclusive, and a null maximum means
 * no upper limit.
 */
public class ProviderPolicy {

    private final String providerName;
    private final BigDecimal minAmount;
    private final BigDecimal maxAmount;
    private final BigDecimal fallbackMinAmount;
    private final BigDecimal fallbackMaxAmount;
    private final Set<String> supportedBanks;

    // No wider fallback range: the provider can only process what it prefers
    public ProviderPolicy(String providerName, BigDecimal minAmount, BigDecimal maxAmount, Set<String> supportedBanks) {
        this(providerName, minAmount, maxAmount, minAmount, maxAmount, supportedBanks);
    }

    public ProviderPolicy(
            String providerName,
            BigDecimal minAmount,
            BigDecimal maxAmount,
            BigDecimal fallbackMinAmount,
            BigDecimal fallbackMaxAmount,
            Set<String> supportedBanks) {
        if (providerName == null || providerName.isBlank()) {
            throw new IllegalArgumentException("Provider name must be provided.");
        }
        if (minAmount == null || minAmount.signum() < 0) {
            throw new IllegalArgumentException("Minimum amount must be zero or more.");
        }
        if (maxAmount != null && maxAmount.compareTo(minAmount) < 0) {
            throw new IllegalArgumentException("Maximum amount cannot be below the minimum.");
        }
        if (fallbackMinAmount == null || fallbackMinAmount.signum() < 0) {
            throw new IllegalArgumentException("Fallback minimum amount must be zero or more.");
        }
        if (fallbackMinAmount.compareTo(minAmount) > 0) {
            throw new IllegalArgumentException("Fallback range must cover the primary range: its minimum cannot be above the primary minimum.");
        }
        if (fallbackMaxAmount != null && (maxAmount == null || fallbackMaxAmount.compareTo(maxAmount) < 0)) {
            throw new IllegalArgumentException("Fallback range must cover the primary range: its maximum cannot be below the primary maximum.");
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
        this.fallbackMinAmount = fallbackMinAmount;
        this.fallbackMaxAmount = fallbackMaxAmount;
        this.supportedBanks = Collections.unmodifiableSet(banks);
    }

    // Is the amount inside the range where this provider is the preferred choice?
    public boolean acceptsAmount(BigDecimal amount) {
        return within(amount, minAmount, maxAmount);
    }

    // Is the amount inside the wider range this provider can process as a backup?
    public boolean acceptsFallbackAmount(BigDecimal amount) {
        return within(amount, fallbackMinAmount, fallbackMaxAmount);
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

    public BigDecimal getFallbackMinAmount() {
        return fallbackMinAmount;
    }

    // Null means no upper limit as a fallback
    public BigDecimal getFallbackMaxAmount() {
        return fallbackMaxAmount;
    }

    public Set<String> getSupportedBanks() {
        return supportedBanks;
    }

    private static boolean within(BigDecimal amount, BigDecimal min, BigDecimal max) {
        if (amount == null || amount.compareTo(min) < 0) {
            return false;
        }
        return max == null || amount.compareTo(max) <= 0;
    }

    // Bank names are compared ignoring case and surrounding spaces
    private static String normalise(String bank) {
        return bank == null ? "" : bank.trim().toUpperCase(Locale.ROOT);
    }
}