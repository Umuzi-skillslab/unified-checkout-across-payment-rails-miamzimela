package com.paynestsystem.routing;

import com.paynestsystem.domain.Transaction;
import com.paynestsystem.risk.RiskAssessment;
import com.paynestsystem.risk.RiskEvaluator;
import com.paynestsystem.risk.TransactionHistory;

/**
 * Handles one payment attempt from start to finish: score its risk, route it,
 * record it in the history, and log one audit line.
 *
 * The history given here must be the same one the risk evaluator reads from,
 * for example risk.getHistory(), otherwise earlier attempts are never counted.
 */
public class RoutingService {

    private final RoutingEngine engine;
    private final RiskEvaluator riskEvaluator;
    private final TransactionHistory history;
    private final DecisionLogger logger;

    public RoutingService(
            RoutingEngine engine,
            RiskEvaluator riskEvaluator,
            TransactionHistory history,
            DecisionLogger logger) {
        if (engine == null || riskEvaluator == null || history == null || logger == null) {
            throw new IllegalArgumentException("Engine, risk evaluator, history and logger must all be provided.");
        }
        this.engine = engine;
        this.riskEvaluator = riskEvaluator;
        this.history = history;
        this.logger = logger;
    }

    public RoutingOutcome handle(Transaction transaction) {
        if (transaction == null) {
            throw new IllegalArgumentException("Transaction must be provided.");
        }

        // Risk is scored before the attempt is recorded, so a payment never counts against itself
        RiskAssessment assessment = riskEvaluator.assess(transaction);
        RouteDecision decision = engine.route(transaction);

        // Every attempt is recorded, including ones that found no provider
        history.record(transaction);
        logger.log(transaction, assessment, decision);

        return new RoutingOutcome(transaction, assessment, decision);
    }
}