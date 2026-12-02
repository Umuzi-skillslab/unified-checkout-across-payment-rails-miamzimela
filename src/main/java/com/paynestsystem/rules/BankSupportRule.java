package com.paynestsystem.rules;

import com.paynestsystem.config.ProviderPolicy;
import com.paynestsystem.domain.Transaction;

/**
 * Matches when the provider supports the transaction's bank.
 */
public class BankSupportRule extends AbstractRoutingRule {

    public BankSupportRule(int priority, ProviderPolicy policy) {
        super(priority, "BankSupport", policy);
    }

    @Override
    public boolean matches(Transaction transaction) {
        return policy().supportsBank(transaction.getBank());
    }

    @Override
    public boolean isBankCheck() {
        return true;
    }
}