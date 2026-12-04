package com.paynestsystem.risk;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;

import org.junit.jupiter.api.Test;

import com.paynestsystem.config.RiskPolicy;
import com.paynestsystem.domain.Transaction;

class BasicRiskEvaluatorTest {

    private final Instant now = Instant.parse("2026-12-02T10:00:00Z");
    private final TransactionHistory history = new TransactionHistory();
    private final BasicRiskEvaluator evaluator = new BasicRiskEvaluator(RiskPolicy.defaults(), history);

    private Transaction tx(String amount, String bank) {
        return new Transaction(amount, bank, now);
    }

    // A negative number puts the attempts after the transaction being evaluated
    private void recordAttempts(int count, String bank, long secondsBeforeNow) {
        for (int i = 0; i < count; i++) {
            history.record(new Transaction("50.00", bank, now.minusSeconds(secondsBeforeNow)));
        }
    }

    @Test
    void smallAmountWithNoHistoryIsLow() {
        assertEquals(RiskLevel.LOW, evaluator.evaluate(tx("100.00", "FNB")));
    }

    @Test
    void amountJustBelowMediumThresholdIsLow() {
        assertEquals(RiskLevel.LOW, evaluator.evaluate(tx("9999.99", "FNB")));
    }

    @Test
    void amountAtMediumThresholdIsMedium() {
        assertEquals(RiskLevel.MEDIUM, evaluator.evaluate(tx("10000.00", "FNB")));
    }

    @Test
    void amountJustBelowHighThresholdIsMedium() {
        assertEquals(RiskLevel.MEDIUM, evaluator.evaluate(tx("49999.99", "FNB")));
    }

    @Test
    void amountAtHighThresholdIsHigh() {
        assertEquals(RiskLevel.HIGH, evaluator.evaluate(tx("50000.00", "FNB")));
    }

    @Test
    void twoEarlierAttemptsStayLow() {
        recordAttempts(2, "FNB", 60);

        assertEquals(RiskLevel.LOW, evaluator.evaluate(tx("100.00", "FNB")));
    }

    @Test
    void threeEarlierAttemptsAreMedium() {
        recordAttempts(3, "FNB", 60);

        assertEquals(RiskLevel.MEDIUM, evaluator.evaluate(tx("100.00", "FNB")));
    }

    @Test
    void fourEarlierAttemptsAreStillMedium() {
        recordAttempts(4, "FNB", 60);

        assertEquals(RiskLevel.MEDIUM, evaluator.evaluate(tx("100.00", "FNB")));
    }

    @Test
    void fiveEarlierAttemptsAreHigh() {
        recordAttempts(5, "FNB", 60);

        assertEquals(RiskLevel.HIGH, evaluator.evaluate(tx("100.00", "FNB")));
    }

    @Test
    void attemptsOlderThanTheWindowAreNotCounted() {
        recordAttempts(5, "FNB", 601);

        assertEquals(RiskLevel.LOW, evaluator.evaluate(tx("100.00", "FNB")));
    }

    @Test
    void attemptExactlyAtTheWindowEdgeIsCounted() {
        recordAttempts(3, "FNB", 600);

        assertEquals(RiskLevel.MEDIUM, evaluator.evaluate(tx("100.00", "FNB")));
    }

    @Test
    void attemptsFromOtherBanksAreNotCounted() {
        recordAttempts(5, "ABSA", 60);

        assertEquals(RiskLevel.LOW, evaluator.evaluate(tx("100.00", "FNB")));
    }

    @Test
    void bankMatchingIgnoresCase() {
        recordAttempts(3, "fnb", 60);

        assertEquals(RiskLevel.MEDIUM, evaluator.evaluate(tx("100.00", "FNB")));
    }

    @Test
    void laterAttemptsAreNotCounted() {
        recordAttempts(5, "FNB", -10);

        assertEquals(RiskLevel.LOW, evaluator.evaluate(tx("100.00", "FNB")));
    }

    @Test
    void highVelocityBeatsAMediumAmount() {
        recordAttempts(5, "FNB", 60);

        assertEquals(RiskLevel.HIGH, evaluator.evaluate(tx("12000.00", "FNB")));
    }

    @Test
    void highAmountBeatsQuietHistory() {
        assertEquals(RiskLevel.HIGH, evaluator.evaluate(tx("60000.00", "FNB")));
    }

    @Test
    void velocityRaisesASmallAmount() {
        recordAttempts(3, "FNB", 60);

        assertEquals(RiskLevel.MEDIUM, evaluator.evaluate(tx("100.00", "FNB")));
    }

    @Test
    void assessmentExplainsAmountAndVelocity() {
        recordAttempts(3, "FNB", 60);

        RiskAssessment assessment = evaluator.assess(tx("12000.00", "FNB"));

        assertEquals(RiskLevel.MEDIUM, assessment.getLevel());
        assertEquals(2, assessment.getReasons().size());
        assertTrue(assessment.getReasons().get(0).contains("at or above the MEDIUM threshold of R10000.00"));
        assertTrue(assessment.getReasons().get(1).contains("3 earlier attempts from FNB in the last 10 minutes"));
    }

    @Test
    void evaluatingDoesNotChangeTheHistory() {
        recordAttempts(2, "FNB", 60);
        Transaction transaction = tx("100.00", "FNB");

        RiskLevel first = evaluator.evaluate(transaction);
        RiskLevel second = evaluator.evaluate(transaction);

        assertEquals(first, second);
        assertEquals(2, history.size());
    }

    @Test
    void changingThePolicyChangesTheLevel() {
        RiskPolicy strict = new RiskPolicy(
                new BigDecimal("100.00"), new BigDecimal("200.00"), Duration.ofMinutes(10), 3, 5);
        BasicRiskEvaluator strictEvaluator = new BasicRiskEvaluator(strict, new TransactionHistory());

        assertEquals(RiskLevel.MEDIUM, strictEvaluator.evaluate(tx("150.00", "FNB")));
        assertEquals(RiskLevel.LOW, evaluator.evaluate(tx("150.00", "FNB")));
    }

    @Test
    void evaluateAndAssessAgree() {
        recordAttempts(4, "FNB", 60);
        Transaction transaction = tx("20000.00", "FNB");

        assertEquals(evaluator.assess(transaction).getLevel(), evaluator.evaluate(transaction));
    }

    @Test
    void noArgConstructorUsesTheDefaultPolicy() {
        BasicRiskEvaluator defaultEvaluator = new BasicRiskEvaluator();

        assertNotNull(defaultEvaluator.getHistory());
        assertEquals(RiskLevel.LOW, defaultEvaluator.evaluate(tx("100.00", "FNB")));
        assertEquals(RiskLevel.MEDIUM, defaultEvaluator.evaluate(tx("10000.00", "FNB")));
    }

    @Test
    void nullTransactionIsRejected() {
        assertThrows(IllegalArgumentException.class, () -> evaluator.evaluate(null));
    }

    @Test
    void constructorRejectsMissingPolicyOrHistory() {
        assertThrows(IllegalArgumentException.class, () -> new BasicRiskEvaluator(null, history));
        assertThrows(IllegalArgumentException.class, () -> new BasicRiskEvaluator(RiskPolicy.defaults(), null));
    }
}