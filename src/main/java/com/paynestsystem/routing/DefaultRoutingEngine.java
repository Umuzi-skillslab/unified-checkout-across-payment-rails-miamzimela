package com.paynestsystem.routing;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import com.paynestsystem.domain.Transaction;
import com.paynestsystem.providers.PaymentProvider;
import com.paynestsystem.rules.RoutingRule;

/**
 * Routes a transaction to a provider by asking the rules in priority order.
 *
 * The policy, in the order it is applied:
 * 1. Rules run in priority order, lowest number first. Equal priorities keep the order given.
 * 2. A provider qualifies when it is available and every primary rule for it matches.
 * 3. No provider supports the bank: no provider is chosen and no fallback is tried.
 * 4. Several providers qualify: the one listed first in the provider list wins.
 * 5. The bank is supported but nobody qualifies: the fallback rules run, and the first
 *    available provider whose fallback rule matches is chosen with fallbackUsed true.
 *    The reason notes any primary rule that provider failed, because it may still
 *    decline the payment when it processes it.
 * 6. If the fallback finds nobody, no provider is chosen and fallbackUsed stays false,
 *    because no fallback was actually used.
 *
 * Every decision lists the rules that actually ran, in the order they ran.
 */
public class DefaultRoutingEngine implements RoutingEngine {

    private final List<RoutingRule> primaryRules = new ArrayList<>();
    private final List<RoutingRule> fallbackRules = new ArrayList<>();
    private final List<PaymentProvider> providers;

    // The order of the providers list is the tie-break order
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

    @Override
    public RouteDecision route(Transaction transaction) {
        if (transaction == null) {
            throw new IllegalArgumentException("Transaction must be provided.");
        }

        List<String> applied = new ArrayList<>();
        Map<String, List<String>> passed = new LinkedHashMap<>();
        Map<String, List<String>> failed = new LinkedHashMap<>();
        for (PaymentProvider provider : providers) {
            passed.put(provider.getName(), new ArrayList<>());
            failed.put(provider.getName(), new ArrayList<>());
        }

        // Providers whose bank rule said no
        Set<String> bankRejected = new HashSet<>();

        for (RoutingRule rule : primaryRules) {
            applied.add(rule.name());
            String providerName = rule.providerName();
            if (rule.matches(transaction)) {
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
                    false);
        }

        List<PaymentProvider> qualified = new ArrayList<>();
        for (PaymentProvider provider : providers) {
            if (failed.get(provider.getName()).isEmpty() && provider.isAvailable()) {
                qualified.add(provider);
            }
        }

        if (!qualified.isEmpty()) {
            return chooseQualified(qualified, passed, applied);
        }
        return useFallback(transaction, applied, failed);
    }

    private RouteDecision chooseQualified(
            List<PaymentProvider> qualified,
            Map<String, List<String>> passed,
            List<String> applied) {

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
        return new RouteDecision(winner, reason, applied, false);
    }

    private RouteDecision useFallback(
            Transaction transaction,
            List<String> applied,
            Map<String, List<String>> failed) {

        String why = explainMisses(failed);

        Set<String> fallbackMatches = new HashSet<>();
        for (RoutingRule rule : fallbackRules) {
            applied.add(rule.name());
            if (rule.matches(transaction)) {
                fallbackMatches.add(rule.providerName());
            }
        }

        for (PaymentProvider provider : providers) {
            if (fallbackMatches.contains(provider.getName()) && provider.isAvailable()) {
                String reason = "Fallback used: no primary provider qualified (" + why + "). "
                        + provider.getName() + " chosen as fallback: its fallback rule matched and it is available.";
                String note = outOfRangeNote(provider, failed);
                if (!note.isEmpty()) {
                    reason = reason + " " + note;
                }
                return new RouteDecision(provider, reason, applied, true);
            }
        }

        return new RouteDecision(
                null,
                "No provider chosen: bank " + transaction.getBank() + " is supported but no provider qualified ("
                        + why + ") and no fallback provider is available.",
                applied,
                false);
    }

    // A fallback provider may have failed a primary rule such as its amount range.
    // Say so, because it may still decline the payment when it processes it.
    private String outOfRangeNote(PaymentProvider provider, Map<String, List<String>> failed) {
        List<String> missed = failed.get(provider.getName());
        if (missed.isEmpty()) {
            return "";
        }
        return "Note: " + provider.getName() + " did not pass " + String.join(", ", missed)
                + ", so it may still decline this payment when processed.";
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
            entries.add(provider.getName() + ": " + String.join(" and ", parts));
        }
        return String.join("; ", entries);
    }
}