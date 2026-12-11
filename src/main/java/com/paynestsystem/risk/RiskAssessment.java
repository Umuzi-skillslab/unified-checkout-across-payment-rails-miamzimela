package com.paynestsystem.risk;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * A risk level together with the reasons it was given, for the audit trail.
 */
public class RiskAssessment {

    private final RiskLevel level;
    private final List<String> reasons;

    public RiskAssessment(RiskLevel level, List<String> reasons) {
        this.level = level;
        this.reasons = new ArrayList<>(reasons);
    }

    public RiskLevel getLevel() {
        return level;
    }

    public List<String> getReasons() {
        return Collections.unmodifiableList(reasons);
    }

    @Override
    public String toString() {
        return "level=" + level + " reasons=" + reasons;
    }
}