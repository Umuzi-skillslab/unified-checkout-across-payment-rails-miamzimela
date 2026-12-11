package com.paynestsystem.routing;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.ByteArrayOutputStream;
import java.io.PrintStream;
import java.time.Instant;
import java.util.List;

import org.junit.jupiter.api.Test;

import com.paynestsystem.config.RoutingConfig;
import com.paynestsystem.domain.Transaction;
import com.paynestsystem.providers.ProviderA;
import com.paynestsystem.providers.ProviderB;
import com.paynestsystem.risk.BasicRiskEvaluator;
import com.paynestsystem.risk.RiskLevel;
import com.paynestsystem.rules.RoutingRules;

class RoutingServiceTest {

    private final Instant now = Instant.parse("2026-12-02T10:00:00Z");
    private final RoutingConfig config = RoutingConfig.defaults();
    private final ProviderA providerA = new ProviderA(config);
    private final ProviderB providerB = new ProviderB(config);
    private final DefaultRoutingEngine engine =
            new DefaultRoutingEngine(RoutingRules.forConfig(config), List.of(providerA, providerB));
    private final BasicRiskEvaluator risk = new BasicRiskEvaluator();
    private final ByteArrayOutputStream captured = new ByteArrayOutputStream();
    private final DecisionLogger logger = new DecisionLogger(new PrintStream(captured, true));
    private final RoutingService service = new RoutingService(engine, risk, risk.getHistory(), logger);

    private Transaction tx(String amount, String bank) {
        return new Transaction(amount, bank, now);
    }

    private String[] printedLines() {
        return captured.toString().trim().split("\\R");
    }

    @Test
    void scenarioLowAmountIsRoutedToProviderA() {
        RoutingOutcome outcome = service.handle(tx("100.00", "FNB"));

        assertSame(providerA, outcome.getDecision().getSelectedProvider());
        assertFalse(outcome.getDecision().isFallbackUsed());
        assertEquals(RiskLevel.LOW, outcome.getRiskLevel());
    }

    @Test
    void scenarioUnsupportedBankHasNoProviderAndNoFallback() {
        RoutingOutcome outcome = service.handle(tx("100.00", "TYMEBANK"));

        assertNull(outcome.getDecision().getSelectedProvider());
        assertFalse(outcome.getDecision().isFallbackUsed());
        assertTrue(outcome.getDecision().getReason().contains("TYMEBANK"));
        assertEquals(RiskLevel.LOW, outcome.getRiskLevel());
    }

    @Test
    void scenarioFallbackIsUsedWhenTheBankIsSupportedButNoProviderQualifies() {
        RoutingOutcome outcome = service.handle(tx("6000.00", "CAPITEC"));

        assertSame(providerA, outcome.getDecision().getSelectedProvider());
        assertTrue(outcome.getDecision().isFallbackUsed());
        assertTrue(outcome.getDecision().getReason().contains("Fallback used"));
    }

    @Test
    void scenarioProviderThatIsDownTriggersTheFallback() {
        providerA.setAvailable(false);

        RoutingOutcome outcome = service.handle(tx("100.00", "FNB"));

        assertSame(providerB, outcome.getDecision().getSelectedProvider());
        assertTrue(outcome.getDecision().isFallbackUsed());
        assertTrue(outcome.getDecision().getReason().contains("unavailable"));
    }

    @Test
    void everyDecisionIsLoggedAsOneLine() {
        service.handle(tx("100.00", "FNB"));
        service.handle(tx("6000.00", "CAPITEC"));

        String[] lines = printedLines();

        assertEquals(2, lines.length);
        assertTrue(lines[0].startsWith("[RouteDecision]"));
        assertTrue(lines[1].startsWith("[RouteDecision]"));
    }

    @Test
    void everyAttemptIsRecordedInTheHistoryIncludingUnsupportedBanks() {
        service.handle(tx("100.00", "TYMEBANK"));
        service.handle(tx("100.00", "FNB"));

        assertEquals(2, risk.getHistory().size());
    }

    @Test
    void attemptsDoNotCountThemselvesButRaiseTheRiskOfLaterOnes() {
        // Attempt number k sees k - 1 earlier attempts from the same bank
        RiskLevel[] expected = {
                RiskLevel.LOW, RiskLevel.LOW, RiskLevel.LOW,
                RiskLevel.MEDIUM, RiskLevel.MEDIUM, RiskLevel.HIGH };

        for (RiskLevel level : expected) {
            assertEquals(level, service.handle(tx("100.00", "FNB")).getRiskLevel());
        }
    }

    @Test
    void highRiskDoesNotChangeTheRoute() {
        RoutingOutcome outcome = service.handle(tx("60000.00", "FNB"));

        assertEquals(RiskLevel.HIGH, outcome.getRiskLevel());
        assertSame(providerB, outcome.getDecision().getSelectedProvider());
        assertFalse(outcome.getDecision().isFallbackUsed());
    }

    @Test
    void logLineCarriesTheRiskLevel() {
        service.handle(tx("60000.00", "FNB"));

        assertTrue(printedLines()[0].contains("risk=HIGH"));
    }

    @Test
    void outcomeHoldsTheTransactionRiskAndDecision() {
        Transaction transaction = tx("100.00", "FNB");

        RoutingOutcome outcome = service.handle(transaction);

        assertSame(transaction, outcome.getTransaction());
        assertEquals(RiskLevel.LOW, outcome.getRiskLevel());
        assertSame(providerA, outcome.getDecision().getSelectedProvider());
    }

    @Test
    void nullTransactionIsRejected() {
        assertThrows(IllegalArgumentException.class, () -> service.handle(null));
    }

    @Test
    void constructorRejectsMissingParts() {
        assertThrows(IllegalArgumentException.class,
                () -> new RoutingService(null, risk, risk.getHistory(), logger));
        assertThrows(IllegalArgumentException.class,
                () -> new RoutingService(engine, null, risk.getHistory(), logger));
        assertThrows(IllegalArgumentException.class,
                () -> new RoutingService(engine, risk, null, logger));
        assertThrows(IllegalArgumentException.class,
                () -> new RoutingService(engine, risk, risk.getHistory(), null));
    }
}