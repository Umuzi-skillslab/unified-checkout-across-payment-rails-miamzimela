package com.paynestsystem.routing;

import com.paynestsystem.domain.Transaction;
import com.paynestsystem.risk.RiskAssessment;
import com.paynestsystem.risk.RiskLevel;

/**
 * Everything decided about one transaction: the transaction itself, its risk assessment
 * (the level and the reasons for it) and the routing decision.
 */
public class RoutingOutcome {

    private final Transaction transaction;
    private final RiskAssessment riskAssessment;
    private final RouteDecision decision;

    public RoutingOutcome(Transaction transaction, RiskAssessment riskAssessment, RouteDecision decision) {
        this.transaction = transaction;
        this.riskAssessment = riskAssessment;
        this.decision = decision;
    }

    public Transaction getTransaction() {
        return transaction;
    }

    public RiskAssessment getRiskAssessment() {
        return riskAssessment;
    }

    public RiskLevel getRiskLevel() {
        return riskAssessment.getLevel();
    }

    public RouteDecision getDecision() {
        return decision;
    }
}