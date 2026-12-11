package com.paynestsystem.rules;

import com.paynestsystem.domain.Transaction;

/**
 * One yes-or-no question the router asks about a transaction. Each rule speaks for
 * one provider and reads its answer from that provider's policy in RoutingConfig.
 *
 * Priority policy: a lower priority number runs first.
 */
public interface RoutingRule {

    // Readable id used in the audit trail, for example Amount[ProviderA]
    String name();

    // The provider this rule speaks for
    String providerName();

    // Lower numbers run first
    int priority();

    boolean matches(Transaction transaction);

    // True only for fallback rules, which the engine asks when no primary provider qualifies
    default boolean isFallback() {
        return false;
    }

    // True only for rules that check bank support, so the engine can tell an
    // unsupported bank apart from an amount that did not fit
    default boolean isBankCheck() {
        return false;
    }
}