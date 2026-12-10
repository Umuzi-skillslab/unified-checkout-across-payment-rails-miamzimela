package com.paynestsystem.rules;

import com.paynestsystem.config.ProviderPolicy;
import com.paynestsystem.domain.Transaction;

/**
 * Matches when the provider supports the transaction's bank and the amount is inside
 * the provider's fallback range, the range it can actually process as a backup. The
 * engine only asks this after no primary provider qualified, so it is the safety net
 * and never the first choice. Because the range is the one the provider processes
 * with, a provider chosen by this rule will not decline the payment.
 */
public class FallbackRule extends AbstractRoutingRule {

    public FallbackRule(int priority, ProviderPolicy policy) {
        super(priority, "Fallback", policy);
    }

    @Override
    public boolean matches(Transaction transaction) {
        return policy().supportsBank(transaction.getBank())
                && policy().acceptsFallbackAmount(transaction.getAmount());
    }

    @Override
    public boolean isFallback() {
        return true;
    }
}