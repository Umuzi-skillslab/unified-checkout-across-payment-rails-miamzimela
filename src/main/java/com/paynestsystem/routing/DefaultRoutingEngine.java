package com.paynestsystem.routing;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import com.paynestsystem.config.RoutingConfig;
import com.paynestsystem.domain.Transaction;
import com.paynestsystem.providers.PaymentProvider;
import com.paynestsystem.rules.RoutingRule;
import com.paynestsystem.rules.RoutingRules;

/**
 * Routes a transaction to a provider by asking the rules in priority order.
 *
 * The policy, in the order it is applied:
 * 1. Rules run in priority order, lowest number first. Equal priorities keep the order given.
 * 2. A provider qualifies when it is available and every primary rule for it matches.
 * 3. No provider supports the bank: no provider is chosen and no fallback is tried.
 * 4. Several providers qualify: the one listed first wins. When the engine is built from a
 *    RoutingConfig, that is the order of the config, so the config always decides the tie-break.
 * 5. The bank is supported but nobody qualifies: the fallback rules run. They check the
 *    wider range each provider can process as a backup, so the first available provider
 *    whose fallback rule matches is chosen with fallbackUsed true and can complete the payment.
 * 6. If no fallback provider can take it (the amount is outside every fallback range, or the
 *    providers are down), no provider is chosen and fallbackUsed stays false, because no
 *    fallback was actually used.
 *
 * Every decision lists the rules that actually ran, in the order they ran, with what
 * each one answered.
 */
public class DefaultRoutingEngine implements RoutingEngine {

    private final List<RoutingRule> primaryRules = new ArrayList<>();
    private final List<RoutingRule> fallbackRules = new ArrayList<>();
    private final List<PaymentProvider> providers;

    /**
     * The safe way to build the engine. The rules come from the config, the providers are
     * put into the config's order, and the wiring is rejected if the providers and the
     * config's policies do not match one to one.
     */
    public DefaultRoutingEngine(RoutingConfig config, List<PaymentProvider> providers) {
        this(RoutingRules.forConfig(config), orderByConfig(config, providers));
    }

    /**
     * Lower-level constructor for callers who supply their own rules. The order of the
     * providers list is the tie-break order, and nothing checks it against a config.
     */
    public DefaultRoutingEngine(List<RoutingRule> rules, List<PaymentProvider> providers) {
        if (rules == null || rules.isEmpty()) {
            throw new IllegalArgumentException("At least one rule is required.");
        }
        if (providers == null || providers.isEmpty()) {
            throw new IllegalArgumentException("At least one provider is required.");
        }

        Set<String> providerNames = new HashSet<>();
        for (PaymentProvider provider : providers) {
            if (provider == null) {
                throw new IllegalArgumentException("Provider cannot be null.");
            }
            if (!providerNames.add(provider.getName())) {
                throw new IllegalArgumentException("Duplicate provider: " + provider.getName());
            }
        }

        List<RoutingRule> ordered = new ArrayList<>();
        for (RoutingRule rule : rules) {
            if (rule == null) {
                throw new IllegalArgumentException("Rule cannot be null.");
            }
            if (!providerNames.contains(rule.providerName())) {
                throw new IllegalArgumentException(rule.name() + " refers to a provider that is not in the provider list.");
            }
            ordered.add(rule);
        }
        // List.sort is stable, so rules with the same priority keep the order they were given
        ordered.sort(Comparator.comparingInt(RoutingRule::priority));

        Set<String> providersWithBankRule = new HashSet<>();
        for (RoutingRule rule : ordered) {
            if (rule.isFallback()) {
                fallbackRules.add(rule);
            } else {
                primaryRules.add(rule);
                if (rule.isBankCheck()) {
                    providersWithBankRule.add(rule.providerName());
                }
            }
        }
        for (PaymentProvider provider : providers) {
            if (!providersWithBankRule.contains(provider.getName())) {
                throw new IllegalArgumentException(provider.getName() + " has no bank support rule.");
            }
        }

        this.providers = new ArrayList<>(providers);
    }

    // Puts the providers into the config's order and rejects any mismatch with the config
    private static List<PaymentProvider> orderByConfig(RoutingConfig config, List<PaymentProvider> providers) {
        if (config == null) {
            throw new IllegalArgumentException("Routing config must be provided.");
        }
        if (providers == null || providers.isEmpty()) {
            throw new IllegalArgumentException("At least one provider is required.");
        }

        Map<String, PaymentProvider> byName = new LinkedHashMap<>();
        for (PaymentProvider provider : providers) {
            if (provider == null) {
                throw new IllegalArgumentException("Provider cannot be null.");
            }
            if (byName.putIfAbsent(provider.getName(), provider) != null) {
                throw new IllegalArgumentException("Duplicate provider: " + provider.getName());
            }
            if (config.findPolicy(provider.getName()).isEmpty()) {
                throw new IllegalArgumentException(provider.getName() + " has no policy in the routing config.");
            }
        }

        List<PaymentProvider> ordered = new ArrayList<>();
        for (String name : config.getProviderPriority()) {
            PaymentProvider provider = byName.get(name);
            if (provider == null) {
                throw new IllegalArgumentException(
                        "The routing config has a policy for " + name + " but no provider was supplied for it.");
            }
            ordered.add(provider);
        }
        return ordered;
    }

    @Override
    public RouteDecision route(Transaction transaction) {
        if (transaction == null) {
            throw new IllegalArgumentException("Transaction must be provided.");
        }

        List<String> applied = new ArrayList<>();
        List<RuleResult> results = new ArrayList<>();
        Map<String, List<String>> passed = new LinkedHashMap<>();
        Map<String, List<String>> failed = new LinkedHashMap<>();
        for (PaymentProvider provider : providers) {
            passed.put(provider.getName(), new ArrayList<>());
            failed.put(provider.getName(), new ArrayList<>());
        }

        // Providers whose bank rule said no
        Set<String> bankRejected = new HashSet<>();

        for (RoutingRule rule : primaryRules) {
            boolean matched = rule.matches(transaction);
            applied.add(rule.name());
            results.add(new RuleResult(rule.name(), matched));

            String providerName = rule.providerName();
            if (matched) {
                passed.get(providerName).add(rule.name());
            } else {
                failed.get(providerName).add(rule.name());
                if (rule.isBankCheck()) {
                    bankRejected.add(providerName);
                }
            }
        }

        // Every provider has a bank rule, so if all of them said no, nobody supports this bank
        if (bankRejected.size() == providers.size()) {
            return new RouteDecision(
                    null,
                    "No provider chosen: no provider supports bank " + transaction.getBank() + ".",
                    applied,
                    false,
                    results);
        }

        List<PaymentProvider> qualified = new ArrayList<>();
        for (PaymentProvider provider : providers) {
            if (failed.get(provider.getName()).isEmpty() && provider.isAvailable()) {
                qualified.add(provider);
            }
        }

        if (!qualified.isEmpty()) {
            return chooseQualified(qualified, passed, applied, results);
        }
        return useFallback(transaction, applied, results, failed);
    }

    private RouteDecision chooseQualified(
            List<PaymentProvider> qualified,
            Map<String, List<String>> passed,
            List<String> applied,
            List<RuleResult> results) {

        PaymentProvider winner = qualified.get(0);
        String reason;
        if (qualified.size() == 1) {
            reason = winner.getName() + " chosen: it passed "
                    + String.join(", ", passed.get(winner.getName())) + " and is available.";
        } else {
            List<String> others = new ArrayList<>();
            for (PaymentProvider provider : qualified.subList(1, qualified.size())) {
                others.add(provider.getName());
            }
            reason = winner.getName() + " chosen over " + String.join(", ", others)
                    + ": all qualified, and " + winner.getName()
                    + " is listed first in the provider order (tie-break).";
        }
        return new RouteDecision(winner, reason, applied, false, results);
    }

    private RouteDecision useFallback(
            Transaction transaction,
            List<String> applied,
            List<RuleResult> results,
            Map<String, List<String>> failed) {

        String why = explainMisses(failed);

        Set<String> fallbackMatches = new HashSet<>();
        Map<String, List<String>> fallbackFailed = new LinkedHashMap<>();
        for (PaymentProvider provider : providers) {
            fallbackFailed.put(provider.getName(), new ArrayList<>());
        }
        for (RoutingRule rule : fallbackRules) {
            boolean matched = rule.matches(transaction);
            applied.add(rule.name());
            results.add(new RuleResult(rule.name(), matched));

            if (matched) {
                fallbackMatches.add(rule.providerName());
            } else {
                fallbackFailed.get(rule.providerName()).add(rule.name());
            }
        }

        for (PaymentProvider provider : providers) {
            if (fallbackMatches.contains(provider.getName()) && provider.isAvailable()) {
                return new RouteDecision(
                        provider,
                        "Fallback used: no primary provider qualified (" + why + "). "
                                + provider.getName() + " chosen as fallback: its fallback rule matched "
                                + "(it supports the bank and the amount is inside its fallback range) and it is available.",
                        applied,
                        true,
                        results);
            }
        }

        return new RouteDecision(
                null,
                "No provider chosen: bank " + transaction.getBank() + " is supported but no provider qualified ("
                        + why + ") and no fallback provider could take it (" + explainMisses(fallbackFailed) + ").",
                applied,
                false,
                results);
    }

    // One short sentence per provider saying why it did not qualify
    private String explainMisses(Map<String, List<String>> failed) {
        List<String> entries = new ArrayList<>();
        for (PaymentProvider provider : providers) {
            List<String> parts = new ArrayList<>();
            List<String> failedRules = failed.get(provider.getName());
            if (!failedRules.isEmpty()) {
                parts.add("failed " + String.join(", ", failedRules));
            }
            if (!provider.isAvailable()) {
                parts.add("unavailable");
            }
            if (parts.isEmpty()) {
                parts.add("no rule matched");
            }
            entries.add(provider.getName() + ": " + String.join(" and ", parts));
        }
        return String.join("; ", entries);
    }
}