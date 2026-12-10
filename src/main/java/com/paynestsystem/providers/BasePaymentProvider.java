package com.paynestsystem.providers;

import com.paynestsystem.config.ProviderPolicy;
import com.paynestsystem.config.RoutingConfig;
import com.paynestsystem.domain.Transaction;

/**
 * Shared behaviour for the simulated providers. A provider takes its name and its
 * limits from its policy in RoutingConfig, and can be switched down for demos and tests.
 */
public abstract class BasePaymentProvider implements PaymentProvider {

    private final ProviderPolicy policy;
    private boolean available = true;

    protected BasePaymentProvider(ProviderPolicy policy) {
        if (policy == null) {
            throw new IllegalArgumentException("Provider policy must be provided.");
        }
        this.policy = policy;
    }

    // Finds a provider's policy in the config, or fails loudly if it is missing
    protected static ProviderPolicy policyFor(RoutingConfig config, String providerName) {
        if (config == null) {
            throw new IllegalArgumentException("Routing config must be provided.");
        }
        return config.findPolicy(providerName).orElseThrow(
                () -> new IllegalArgumentException("No policy configured for " + providerName));
    }

    @Override
    public String getName() {
        return policy.getProviderName();
    }

    @Override
    public boolean isAvailable() {
        return available;
    }

    // Lets a demo or a test take the provider down and bring it back
    public void setAvailable(boolean available) {
        this.available = available;
    }

    @Override
    public boolean process(Transaction transaction) {
        if (transaction == null) {
            throw new IllegalArgumentException("Transaction must be provided.");
        }
        if (!available) {
            throw new ProviderUnavailableException(getName());
        }
        // Like a real processor, it declines anything its own policy does not cover.
        // The fallback range covers the preferred range, so it is the most it can process.
        return policy.supportsBank(transaction.getBank())
                && policy.acceptsFallbackAmount(transaction.getAmount());
    }

    @Override
    public String toString() {
        return getName();
    }
}