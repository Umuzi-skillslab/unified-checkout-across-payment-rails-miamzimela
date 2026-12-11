package com.paynestsystem.routing;

import java.util.Objects;

/**
 * What one rule answered for one transaction: its name, and whether it matched.
 */
public class RuleResult {

    private final String ruleName;
    private final boolean matched;

    public RuleResult(String ruleName, boolean matched) {
        if (ruleName == null || ruleName.isBlank()) {
            throw new IllegalArgumentException("Rule name must be provided.");
        }
        this.ruleName = ruleName;
        this.matched = matched;
    }

    public String getRuleName() {
        return ruleName;
    }

    public boolean isMatched() {
        return matched;
    }

    // Written as it appears in the audit line, for example Amount[ProviderB]:failed
    @Override
    public String toString() {
        return ruleName + ":" + (matched ? "matched" : "failed");
    }

    @Override
    public boolean equals(Object other) {
        if (this == other) {
            return true;
        }
        if (!(other instanceof RuleResult)) {
            return false;
        }
        RuleResult that = (RuleResult) other;
        return matched == that.matched && ruleName.equals(that.ruleName);
    }

    @Override
    public int hashCode() {
        return Objects.hash(ruleName, matched);
    }
}