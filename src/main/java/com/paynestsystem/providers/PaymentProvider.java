package com.paynestsystem.providers;

import com.paynestsystem.domain.Transaction;

/**
 * An upstream payment processor that a transaction can be routed to.
 */
public interface PaymentProvider {

    // Matches the provider's name in RoutingConfig
    String getName();

    // False while the provider is down, so the router must not pick it
    boolean isAvailable();

    /**
     * Tries to process the transaction.
     *
     * @return true if the provider accepted it, false if the provider declined it
     *         because the bank or amount is outside what it supports
     * @throws ProviderUnavailableException if the provider is down
     */
    boolean process(Transaction transaction);
}