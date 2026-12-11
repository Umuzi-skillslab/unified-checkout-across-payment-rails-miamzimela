package com.paynestsystem.risk;

import java.util.List;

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

    /**
     * The same level together with the reasons behind it. An evaluator that has no
     * reasons to give can leave this as it is.
     */
    default RiskAssessment assess(Transaction transaction) {
        return new RiskAssessment(evaluate(transaction), List.of("This evaluator does not give reasons."));
    }
}