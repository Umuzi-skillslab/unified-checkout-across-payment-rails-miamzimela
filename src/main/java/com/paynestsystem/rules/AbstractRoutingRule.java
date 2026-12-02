package com.paynestsystem.rules;

import com.paynestsystem.config.ProviderPolicy;

/**
 * Shared wiring for rules: a priority, a label, and the policy of the one provider
 * the rule speaks for.
 */
public abstract class AbstractRoutingRule implements RoutingRule {

    private final int priority;
    private final String label;
    private final ProviderPolicy policy;

    protected AbstractRoutingRule(int priority, String label, ProviderPolicy policy) {
        if (policy == null) {
            throw new IllegalArgumentException("Provider policy must be provided.");
        }
        this.priority = priority;
        this.label = label;
        this.policy = policy;
    }

    protected ProviderPolicy policy() {
        return policy;
    }

    @Override
    public int priority() {
        return priority;
    }

    @Override
    public String providerName() {
        return policy.getProviderName();
    }

    @Override
    public String name() {
        return label + "[" + providerName() + "]";
    }

    @Override
    public String toString() {
        return name();
    }
}