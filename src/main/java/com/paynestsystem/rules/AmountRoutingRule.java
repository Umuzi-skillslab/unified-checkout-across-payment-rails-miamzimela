package com.paynestsystem.rules;

import com.paynestsystem.config.ProviderPolicy;
import com.paynestsystem.domain.Transaction;

/**
 * Matches when the transaction amount is inside the provider's range. Both ends
 * of the range are inclusive, and the limits come from the provider's policy.
 */
public class AmountRoutingRule extends AbstractRoutingRule {

    public AmountRoutingRule(int priority, ProviderPolicy policy) {
        super(priority, "Amount", policy);
    }

    @Override
    public boolean matches(Transaction transaction) {
        return policy().acceptsAmount(transaction.getAmount());
    }
}