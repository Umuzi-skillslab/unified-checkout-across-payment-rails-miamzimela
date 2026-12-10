package com.paynestsystem.config;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/**
 * All routing policy in one place. The order of the policies is the tie-break
 * order: when more than one provider qualifies, the one listed first wins.
 */
public class RoutingConfig {

    // Rule priorities: a lower number runs first. The gaps leave room for new kinds of rule.
    public static final int BANK_SUPPORT_PRIORITY = 10;
    public static final int AMOUNT_PRIORITY = 20;
    public static final int FALLBACK_PRIORITY = 90;

    private final Map<String, ProviderPolicy> policies = new LinkedHashMap<>();

    public RoutingConfig(List<ProviderPolicy> providerPolicies) {
        if (providerPolicies == null || providerPolicies.isEmpty()) {
            throw new IllegalArgumentException("At least one provider policy is required.");
        }
        for (ProviderPolicy policy : providerPolicies) {
            if (policy == null) {
                throw new IllegalArgumentException("Provider policy cannot be null.");
            }
            if (policies.putIfAbsent(policy.getProviderName(), policy) != null) {
                throw new IllegalArgumentException("Duplicate provider policy: " + policy.getProviderName());
            }
        }
    }

    // Provider names in tie-break order
    public List<String> getProviderPriority() {
        return new ArrayList<>(policies.keySet());
    }

    public List<ProviderPolicy> getPolicies() {
        return List.copyOf(policies.values());
    }

    public Optional<ProviderPolicy> findPolicy(String providerName) {
        return Optional.ofNullable(policies.get(providerName));
    }

    public boolean isBankSupportedByAny(String bank) {
        return policies.values().stream().anyMatch(policy -> policy.supportsBank(bank));
    }

    /**
     * The policy PayNest runs with today. Every number here is a business decision,
     * so change it here and nowhere else.
     */
    public static RoutingConfig defaults() {
        // Provider A is the cheap rail, so it prefers small payments for fewer banks.
        // As a backup it can still process up to R10,000.
        ProviderPolicy providerA = new ProviderPolicy(
                "ProviderA",
                BigDecimal.ZERO,
                new BigDecimal("5000.00"),
                BigDecimal.ZERO,
                new BigDecimal("10000.00"),
                Set.of("FNB", "ABSA", "CAPITEC"));

        // Provider B prefers payments from R2,000 and has no upper limit, with more banks.
        // As a backup it can process any amount, small ones included.
        ProviderPolicy providerB = new ProviderPolicy(
                "ProviderB",
                new BigDecimal("2000.00"),
                null,
                BigDecimal.ZERO,
                null,
                Set.of("FNB", "ABSA", "NEDBANK", "STANDARD BANK"));

        // A is listed first, so it wins when both providers qualify
        return new RoutingConfig(List.of(providerA, providerB));
    }
}