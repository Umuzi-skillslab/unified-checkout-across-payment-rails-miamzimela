package com.paynestsystem.routing;

import java.io.PrintStream;
import java.util.ArrayList;
import java.util.List;

import com.paynestsystem.domain.Transaction;
import com.paynestsystem.providers.PaymentProvider;
import com.paynestsystem.risk.RiskAssessment;
import com.paynestsystem.risk.RiskLevel;

/**
 * Writes one readable line per routing decision, so a reviewer can see what came in,
 * how risky it looked and why, which provider was chosen, whether the fallback was used,
 * what each rule answered in the order they ran, and the reason for the decision.
 */
public class DecisionLogger {

    private final PrintStream out;

    public DecisionLogger() {
        this(System.out);
    }

    // A different stream lets tests capture what would have gone to the console
    public DecisionLogger(PrintStream out) {
        if (out == null) {
            throw new IllegalArgumentException("Output stream must be provided.");
        }
        this.out = out;
    }

    // Builds the full audit line, with the reasons behind the risk label, without printing it
    public String format(Transaction transaction, RiskAssessment assessment, RouteDecision decision) {
        if (assessment == null) {
            throw new IllegalArgumentException("Risk assessment must be provided.");
        }
        return build(transaction, assessment.getLevel(), assessment.getReasons(), decision);
    }

    // For callers that only have a risk level, so the line carries no risk explanation
    public String format(Transaction transaction, RiskLevel risk, RouteDecision decision) {
        if (risk == null) {
            throw new IllegalArgumentException("Risk level must be provided.");
        }
        return build(transaction, risk, List.of(), decision);
    }

    public void log(Transaction transaction, RiskAssessment assessment, RouteDecision decision) {
        out.println(format(transaction, assessment, decision));
    }

    public void log(Transaction transaction, RiskLevel risk, RouteDecision decision) {
        out.println(format(transaction, risk, decision));
    }

    // Decision-only line, for callers that do not have the transaction and risk to hand
    public void log(RouteDecision decision) {
        out.println("[RouteDecision] " + describe(decision));
    }

    private String build(Transaction transaction, RiskLevel risk, List<String> reasons, RouteDecision decision) {
        if (transaction == null) {
            throw new IllegalArgumentException("Transaction must be provided.");
        }
        String riskPart = "risk=" + risk;
        if (!reasons.isEmpty()) {
            riskPart = riskPart + " riskWhy=\"" + String.join("; ", reasons) + "\"";
        }
        return "[RouteDecision] time=" + transaction.getTimestamp()
                + " bank=" + transaction.getBank()
                + " amount=R" + transaction.getAmount()
                + " " + riskPart
                + " " + describe(decision);
    }

    private String describe(RouteDecision decision) {
        if (decision == null) {
            throw new IllegalArgumentException("Decision must be provided.");
        }
        PaymentProvider provider = decision.getSelectedProvider();
        String providerName = provider == null ? "none" : provider.getName();
        return "provider=" + providerName
                + " fallback=" + decision.isFallbackUsed()
                + " rules=" + describeRules(decision)
                + " reason=\"" + decision.getReason() + "\"";
    }

    // Each rule with what it answered, or just the names when no answers were recorded
    private String describeRules(RouteDecision decision) {
        List<String> parts = new ArrayList<>();
        if (decision.getRuleResults().isEmpty()) {
            parts.addAll(decision.getAppliedRules());
        } else {
            for (RuleResult result : decision.getRuleResults()) {
                parts.add(result.toString());
            }
        }
        return String.join(" > ", parts);
    }
}