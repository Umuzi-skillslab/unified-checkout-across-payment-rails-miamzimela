package com.paynestsystem.routing;

import java.io.PrintStream;

import com.paynestsystem.domain.Transaction;
import com.paynestsystem.providers.PaymentProvider;
import com.paynestsystem.risk.RiskLevel;

/**
 * Writes one readable line per routing decision, so a reviewer can see what came in,
 * how risky it looked, which provider was chosen, whether the fallback was used,
 * which rules ran in order, and why.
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

    // Builds the full audit line without printing it
    public String format(Transaction transaction, RiskLevel risk, RouteDecision decision) {
        if (transaction == null) {
            throw new IllegalArgumentException("Transaction must be provided.");
        }
        if (risk == null) {
            throw new IllegalArgumentException("Risk level must be provided.");
        }
        return "[RouteDecision] time=" + transaction.getTimestamp()
                + " bank=" + transaction.getBank()
                + " amount=R" + transaction.getAmount()
                + " risk=" + risk
                + " " + describe(decision);
    }

    public void log(Transaction transaction, RiskLevel risk, RouteDecision decision) {
        out.println(format(transaction, risk, decision));
    }

    // Decision-only line, for callers that do not have the transaction and risk to hand
    public void log(RouteDecision decision) {
        out.println("[RouteDecision] " + describe(decision));
    }

    private String describe(RouteDecision decision) {
        if (decision == null) {
            throw new IllegalArgumentException("Decision must be provided.");
        }
        PaymentProvider provider = decision.getSelectedProvider();
        String providerName = provider == null ? "none" : provider.getName();
        return "provider=" + providerName
                + " fallback=" + decision.isFallbackUsed()
                + " rules=" + String.join(" > ", decision.getAppliedRules())
                + " reason=\"" + decision.getReason() + "\"";
    }
}