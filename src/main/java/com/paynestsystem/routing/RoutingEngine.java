package com.paynestsystem.routing;

import com.paynestsystem.domain.Transaction;

/**
 * Chooses a payment provider for a transaction by asking the routing rules.
 */
public interface RoutingEngine {

    /**
     * @param transaction the transaction to route
     * @return the decision: the chosen provider (or none), the reason, the rules that
     *         ran in order, and whether a fallback was used
     */
    RouteDecision route(Transaction transaction);
}