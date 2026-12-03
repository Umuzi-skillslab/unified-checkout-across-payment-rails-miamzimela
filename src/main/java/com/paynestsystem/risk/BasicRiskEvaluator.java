package com.paynestsystem.risk;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

import com.paynestsystem.config.RiskPolicy;
import com.paynestsystem.domain.Transaction;

/**
 * Gives a transaction a risk level from two signals, both taken from the policy:
 * the size of the amount, and how many earlier attempts the same bank made inside
 * the look-back window. The level is the higher of the two.
 *
 * Evaluating never changes the history. Whoever handles the payment records it
 * in the history afterwards.
 */
public class BasicRiskEvaluator implements RiskEvaluator {

    private final RiskPolicy policy;
    private final TransactionHistory history;

    public BasicRiskEvaluator() {
        this(RiskPolicy.defaults(), new TransactionHistory());
    }

    public BasicRiskEvaluator(RiskPolicy policy, TransactionHistory history) {
        if (policy == null) {
            throw new IllegalArgumentException("Risk policy must be provided.");
        }
        if (history == null) {
            throw new IllegalArgumentException("Transaction history must be provided.");
        }
        this.policy = policy;
        this.history = history;
    }

    public TransactionHistory getHistory() {
        return history;
    }

    @Override
    public RiskLevel evaluate(Transaction transaction) {
        return assess(transaction).getLevel();
    }

    // Same decision as evaluate, plus the reasons behind it
    public RiskAssessment assess(Transaction transaction) {
        if (transaction == null) {
            throw new IllegalArgumentException("Transaction must be provided.");
        }

        List<String> reasons = new ArrayList<>();
        RiskLevel byAmount = levelByAmount(transaction, reasons);
        RiskLevel byVelocity = levelByVelocity(transaction, reasons);

        // The enum is declared LOW, MEDIUM, HIGH, so the larger one is the higher risk
        RiskLevel level = byAmount.compareTo(byVelocity) >= 0 ? byAmount : byVelocity;
        return new RiskAssessment(level, reasons);
    }

    private RiskLevel levelByAmount(Transaction transaction, List<String> reasons) {
        var amount = transaction.getAmount();
        if (amount.compareTo(policy.getHighAmount()) >= 0) {
            reasons.add("Amount R" + amount + " is at or above the HIGH threshold of R" + policy.getHighAmount());
            return RiskLevel.HIGH;
        }
        if (amount.compareTo(policy.getMediumAmount()) >= 0) {
            reasons.add("Amount R" + amount + " is at or above the MEDIUM threshold of R" + policy.getMediumAmount());
            return RiskLevel.MEDIUM;
        }
        reasons.add("Amount R" + amount + " is below the MEDIUM threshold of R" + policy.getMediumAmount());
        return RiskLevel.LOW;
    }

    private RiskLevel levelByVelocity(Transaction transaction, List<String> reasons) {
        Instant to = transaction.getTimestamp();
        Instant from = to.minus(policy.getVelocityWindow());
        int attempts = history.countAttempts(transaction.getBank(), from, to);

        String seen = attempts + " earlier attempts from " + transaction.getBank()
                + " in the last " + describe(policy.getVelocityWindow());

        if (attempts >= policy.getHighAttempts()) {
            reasons.add(seen + ", at or above the HIGH threshold of " + policy.getHighAttempts());
            return RiskLevel.HIGH;
        }
        if (attempts >= policy.getMediumAttempts()) {
            reasons.add(seen + ", at or above the MEDIUM threshold of " + policy.getMediumAttempts());
            return RiskLevel.MEDIUM;
        }
        reasons.add(seen + ", below the MEDIUM threshold of " + policy.getMediumAttempts());
        return RiskLevel.LOW;
    }

    // Whole minutes read as minutes, anything else as seconds
    private String describe(Duration window) {
        long minutes = window.toMinutes();
        if (Duration.ofMinutes(minutes).equals(window)) {
            return minutes == 1 ? "1 minute" : minutes + " minutes";
        }
        return window.getSeconds() + " seconds";
    }
}