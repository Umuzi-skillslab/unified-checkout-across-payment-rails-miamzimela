package com.paynestsystem.rules;

import com.paynestsystem.config.ProviderPolicy;
import com.paynestsystem.domain.Transaction;

/**
 * Matches when the provider supports the transaction's bank, whatever the amount.
 * The engine only asks this after no primary provider qualified, so it is the
 * safety net and never the first choice.
 */
public class FallbackRule extends AbstractRoutingRule {

    public FallbackRule(int priority, ProviderPolicy policy) {
        super(priority, "Fallback", policy);
    }

    @Override
    public boolean matches(Transaction transaction) {
        return policy().supportsBank(transaction.getBank());
    }

    @Override
    public boolean isFallback() {
        return true;
    }
}