package com.paynestsystem.risk;

import com.paynestsystem.domain.Transaction;

/**
 * Gives a transaction a risk level for review teams to prioritise.
 */
public interface RiskEvaluator {

    /**
     * The level comes only from the transaction and the evaluator's stated policy
     * and history, so it can always be explained afterwards.
     */
    RiskLevel evaluate(Transaction transaction);
}