package com.paynestsystem.routing;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import com.paynestsystem.providers.PaymentProvider;

/**
 * The result of routing one transaction: which provider was chosen and why.
 *
 * The selected provider is null when none could be chosen. fallbackUsed is true only
 * when the bank was supported, no primary provider qualified and a fallback provider
 * was chosen. An unsupported bank never counts as a fallback.
 *
 * appliedRules lists the names of the rules that ran, in order. ruleResults lists the
 * same rules in the same order with what each one answered.
 */
public class RouteDecision {

    private final PaymentProvider selectedProvider;
    private final String reason;
    private final List<String> appliedRules;
    private final boolean fallbackUsed;
    private final List<RuleResult> ruleResults;

    // Without per-rule answers
    public RouteDecision(
            PaymentProvider selectedProvider,
            String reason,
            List<String> appliedRules,
            boolean fallbackUsed) {
        this(selectedProvider, reason, appliedRules, fallbackUsed, null);
    }

    public RouteDecision(
            PaymentProvider selectedProvider,
            String reason,
            List<String> appliedRules,
            boolean fallbackUsed,
            List<RuleResult> ruleResults) {
        this.selectedProvider = selectedProvider;
        this.reason = reason;
        this.appliedRules = appliedRules != null
                ? new ArrayList<>(appliedRules)
                : new ArrayList<>();
        this.fallbackUsed = fallbackUsed;
        this.ruleResults = ruleResults != null
                ? new ArrayList<>(ruleResults)
                : new ArrayList<>();
    }

    public PaymentProvider getSelectedProvider() {
        return selectedProvider;
    }

    // A human-readable explanation of the decision
    public String getReason() {
        return reason;
    }

    // Names of the rules that actually ran, in the order they ran
    public List<String> getAppliedRules() {
        return Collections.unmodifiableList(appliedRules);
    }

    // The same rules in the same order, each with whether it matched
    public List<RuleResult> getRuleResults() {
        return Collections.unmodifiableList(ruleResults);
    }

    public boolean isFallbackUsed() {
        return fallbackUsed;
    }
}