package com.paynestsystem.routing;

import com.paynestsystem.domain.Transaction;
import com.paynestsystem.risk.RiskLevel;

/**
 * Everything decided about one transaction: the transaction itself, its risk level
 * and the routing decision.
 */
public class RoutingOutcome {

    private final Transaction transaction;
    private final RiskLevel riskLevel;
    private final RouteDecision decision;

    public RoutingOutcome(Transaction transaction, RiskLevel riskLevel, RouteDecision decision) {
        this.transaction = transaction;
        this.riskLevel = riskLevel;
        this.decision = decision;
    }

    public Transaction getTransaction() {
        return transaction;
    }

    public RiskLevel getRiskLevel() {
        return riskLevel;
    }

    public RouteDecision getDecision() {
        return decision;
    }
}