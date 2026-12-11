package com.paynestsystem.routing;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.ByteArrayOutputStream;
import java.io.PrintStream;
import java.time.Instant;
import java.util.List;
import java.util.stream.Collectors;

import org.junit.jupiter.api.Test;

import com.paynestsystem.config.RoutingConfig;
import com.paynestsystem.domain.Transaction;
import com.paynestsystem.providers.PaymentProvider;
import com.paynestsystem.providers.ProviderA;
import com.paynestsystem.providers.ProviderB;
import com.paynestsystem.risk.RiskAssessment;
import com.paynestsystem.risk.RiskLevel;

class DecisionLoggerTest {

    private final Instant now = Instant.parse("2026-12-02T10:00:00Z");
    private final RoutingConfig config = RoutingConfig.defaults();
    private final List<PaymentProvider> providers = List.of(new ProviderA(config), new ProviderB(config));
    private final DefaultRoutingEngine engine = new DefaultRoutingEngine(config, providers);
    private final ByteArrayOutputStream captured = new ByteArrayOutputStream();
    private final DecisionLogger logger = new DecisionLogger(new PrintStream(captured, true));

    private Transaction tx(String amount, String bank) {
        return new Transaction(amount, bank, now);
    }

    @Test
    void lineForAChosenProviderShowsEveryField() {
        Transaction transaction = tx("100.00", "FNB");
        RouteDecision decision = engine.route(transaction);

        String line = logger.format(transaction, RiskLevel.LOW, decision);

        assertEquals("[RouteDecision] time=2026-12-02T10:00:00Z bank=FNB amount=R100.00 risk=LOW "
                + "provider=ProviderA fallback=false "
                + "rules=BankSupport[ProviderA]:matched > BankSupport[ProviderB]:matched"
                + " > Amount[ProviderA]:matched > Amount[ProviderB]:failed "
                + "reason=\"ProviderA chosen: it passed BankSupport[ProviderA], Amount[ProviderA] and is available.\"",
                line);
    }

    @Test
    void unsupportedBankLineShowsNoProviderAndNoFallback() {
        Transaction transaction = tx("100.00", "TYMEBANK");
        RouteDecision decision = engine.route(transaction);

        String line = logger.format(transaction, RiskLevel.LOW, decision);

        assertTrue(line.contains("provider=none fallback=false"));
        assertTrue(line.contains("no provider supports bank TYMEBANK"));
        assertFalse(line.contains("Fallback["));
    }

    @Test
    void fallbackLineShowsFallbackTrueAndTheFallbackRulesThatRan() {
        Transaction transaction = tx("6000.00", "CAPITEC");
        RouteDecision decision = engine.route(transaction);

        String line = logger.format(transaction, RiskLevel.LOW, decision);

        assertTrue(line.contains("provider=ProviderA fallback=true"));
        assertTrue(line.contains("Fallback[ProviderA]:matched"));
        assertTrue(line.contains("Fallback used"));
    }

    @Test
    void lineStaysOnOneLine() {
        Transaction transaction = tx("6000.00", "CAPITEC");
        RouteDecision decision = engine.route(transaction);

        String line = logger.format(transaction, RiskLevel.LOW, decision);

        assertFalse(line.contains("\n"));
        assertFalse(line.contains("\r"));
    }

    @Test
    void riskLevelIsShownInTheLine() {
        Transaction transaction = tx("100.00", "FNB");
        RouteDecision decision = engine.route(transaction);

        assertTrue(logger.format(transaction, RiskLevel.HIGH, decision).contains("risk=HIGH"));
        assertTrue(logger.format(transaction, RiskLevel.MEDIUM, decision).contains("risk=MEDIUM"));
    }

    @Test
    void logPrintsTheFormattedLine() {
        Transaction transaction = tx("100.00", "FNB");
        RouteDecision decision = engine.route(transaction);

        logger.log(transaction, RiskLevel.MEDIUM, decision);

        assertEquals(logger.format(transaction, RiskLevel.MEDIUM, decision) + System.lineSeparator(),
                captured.toString());
    }

    @Test
    void logWithOnlyADecisionPrintsTheDecisionPart() {
        RouteDecision decision = engine.route(tx("100.00", "FNB"));

        logger.log(decision);

        assertTrue(captured.toString().trim()
                .startsWith("[RouteDecision] provider=ProviderA fallback=false rules="));
    }

    @Test
    void rulesAreListedInTheOrderTheyRanWithTheirAnswers() {
        Transaction transaction = tx("100.00", "FNB");
        RouteDecision decision = engine.route(transaction);

        String line = logger.format(transaction, RiskLevel.LOW, decision);

        String expected = decision.getRuleResults().stream()
                .map(RuleResult::toString).collect(Collectors.joining(" > "));
        assertTrue(line.contains("rules=" + expected));
    }

    @Test
    void missingInputsAreRejected() {
        Transaction transaction = tx("100.00", "FNB");
        RouteDecision decision = engine.route(transaction);

        assertThrows(IllegalArgumentException.class, () -> logger.format(null, RiskLevel.LOW, decision));
        assertThrows(IllegalArgumentException.class, () -> logger.format(transaction, (RiskLevel) null, decision));
        assertThrows(IllegalArgumentException.class, () -> logger.format(transaction, (RiskAssessment) null, decision));
        assertThrows(IllegalArgumentException.class, () -> logger.format(transaction, RiskLevel.LOW, null));
        assertThrows(IllegalArgumentException.class, () -> logger.log((RouteDecision) null));
    }

    @Test
    void loggerNeedsAnOutputStream() {
        assertThrows(IllegalArgumentException.class, () -> new DecisionLogger(null));
    }
}