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
import com.paynestsystem.providers.ProviderA;
import com.paynestsystem.providers.ProviderB;
import com.paynestsystem.risk.BasicRiskEvaluator;
import com.paynestsystem.risk.RiskAssessment;
import com.paynestsystem.risk.RiskEvaluator;
import com.paynestsystem.risk.RiskLevel;

class AuditTrailTest {

    private final Instant now = Instant.parse("2026-12-02T10:00:00Z");
    private final RoutingConfig config = RoutingConfig.defaults();
    private final DefaultRoutingEngine engine =
            new DefaultRoutingEngine(config, List.of(new ProviderA(config), new ProviderB(config)));
    private final BasicRiskEvaluator risk = new BasicRiskEvaluator();
    private final ByteArrayOutputStream captured = new ByteArrayOutputStream();
    private final DecisionLogger logger = new DecisionLogger(new PrintStream(captured, true));
    private final RoutingService service = new RoutingService(engine, risk, risk.getHistory(), logger);

    private Transaction tx(String amount, String bank) {
        return new Transaction(amount, bank, now);
    }

    private List<String> answers(RouteDecision decision) {
        return decision.getRuleResults().stream().map(RuleResult::toString).collect(Collectors.toList());
    }

    private String printed() {
        return captured.toString().trim();
    }

    @Test
    void ruleResultsShowMatchedOrFailedForEachRule() {
        RouteDecision decision = engine.route(tx("100.00", "FNB"));

        assertEquals(List.of(
                "BankSupport[ProviderA]:matched", "BankSupport[ProviderB]:matched",
                "Amount[ProviderA]:matched", "Amount[ProviderB]:failed"),
                answers(decision));
    }

    @Test
    void ruleResultNamesMatchTheAppliedRules() {
        RouteDecision decision = engine.route(tx("6000.00", "CAPITEC"));

        List<String> names = decision.getRuleResults().stream()
                .map(RuleResult::getRuleName).collect(Collectors.toList());

        assertEquals(decision.getAppliedRules(), names);
    }

    @Test
    void fallbackRulesAreIncludedInTheResults() {
        RouteDecision decision = engine.route(tx("6000.00", "CAPITEC"));

        assertEquals(List.of(
                "BankSupport[ProviderA]:matched", "BankSupport[ProviderB]:failed",
                "Amount[ProviderA]:failed", "Amount[ProviderB]:matched",
                "Fallback[ProviderA]:matched", "Fallback[ProviderB]:failed"),
                answers(decision));
    }

    @Test
    void unsupportedBankResultsShowEachRulesOwnAnswerAndNoFallbackRules() {
        RouteDecision decision = engine.route(tx("100.00", "TYMEBANK"));

        assertEquals(List.of(
                "BankSupport[ProviderA]:failed", "BankSupport[ProviderB]:failed",
                "Amount[ProviderA]:matched", "Amount[ProviderB]:failed"),
                answers(decision));
    }

    @Test
    void decisionBuiltWithoutResultsHasNone() {
        RouteDecision decision = new RouteDecision(null, "x", List.of("Some[Rule]"), false);

        assertTrue(decision.getRuleResults().isEmpty());
        assertEquals(List.of("Some[Rule]"), decision.getAppliedRules());
    }

    @Test
    void ruleResultsCannotBeModified() {
        RouteDecision decision = engine.route(tx("100.00", "FNB"));

        assertThrows(UnsupportedOperationException.class,
                () -> decision.getRuleResults().add(new RuleResult("Extra[Rule]", true)));
    }

    @Test
    void ruleResultNeedsAName() {
        assertThrows(IllegalArgumentException.class, () -> new RuleResult(null, true));
        assertThrows(IllegalArgumentException.class, () -> new RuleResult("  ", false));
    }

    @Test
    void logLineShowsEachRulesResult() {
        Transaction transaction = tx("100.00", "FNB");
        RouteDecision decision = engine.route(transaction);

        String line = new DecisionLogger().format(transaction, RiskLevel.LOW, decision);

        assertTrue(line.contains("rules=BankSupport[ProviderA]:matched > BankSupport[ProviderB]:matched"
                + " > Amount[ProviderA]:matched > Amount[ProviderB]:failed"));
    }

    @Test
    void logLineExplainsAHighRiskFromTheAmount() {
        service.handle(tx("60000.00", "FNB"));

        String line = printed();

        assertTrue(line.contains("risk=HIGH"));
        assertTrue(line.contains("riskWhy=\""));
        assertTrue(line.contains("Amount R60000.00 is at or above the HIGH threshold of R50000.00"));
        assertTrue(line.contains("0 earlier attempts from FNB in the last 10 minutes"));
    }

    @Test
    void logLineExplainsAHighRiskFromRecentAttempts() {
        for (int i = 0; i < 5; i++) {
            risk.getHistory().record(new Transaction("50.00", "FNB", now.minusSeconds(60)));
        }

        service.handle(tx("100.00", "FNB"));

        String line = printed();

        assertTrue(line.contains("risk=HIGH"));
        assertTrue(line.contains("5 earlier attempts from FNB in the last 10 minutes, at or above the HIGH threshold of 5"));
    }

    @Test
    void outcomeCarriesTheRiskAssessment() {
        RoutingOutcome outcome = service.handle(tx("100.00", "FNB"));

        assertEquals(RiskLevel.LOW, outcome.getRiskLevel());
        assertEquals(RiskLevel.LOW, outcome.getRiskAssessment().getLevel());
        assertEquals(2, outcome.getRiskAssessment().getReasons().size());
    }

    @Test
    void lineWithOnlyALevelHasNoRiskExplanation() {
        Transaction transaction = tx("100.00", "FNB");
        RouteDecision decision = engine.route(transaction);

        String line = new DecisionLogger().format(transaction, RiskLevel.MEDIUM, decision);

        assertTrue(line.contains("risk=MEDIUM provider="));
        assertFalse(line.contains("riskWhy"));
    }

    @Test
    void fullLineWithRiskExplanationWordForWord() {
        Transaction transaction = tx("100.00", "FNB");
        RiskAssessment assessment = risk.assess(transaction);
        RouteDecision decision = engine.route(transaction);

        String line = new DecisionLogger().format(transaction, assessment, decision);

        assertEquals("[RouteDecision] time=2026-12-02T10:00:00Z bank=FNB amount=R100.00 risk=LOW "
                + "riskWhy=\"Amount R100.00 is below the MEDIUM threshold of R10000.00; "
                + "0 earlier attempts from FNB in the last 10 minutes, below the MEDIUM threshold of 3\" "
                + "provider=ProviderA fallback=false "
                + "rules=BankSupport[ProviderA]:matched > BankSupport[ProviderB]:matched"
                + " > Amount[ProviderA]:matched > Amount[ProviderB]:failed "
                + "reason=\"ProviderA chosen: it passed BankSupport[ProviderA], Amount[ProviderA] and is available.\"",
                line);
    }

    @Test
    void evaluatorWithoutReasonsStillGivesAnAssessment() {
        RiskEvaluator plain = transaction -> RiskLevel.MEDIUM;

        RiskAssessment assessment = plain.assess(tx("100.00", "FNB"));

        assertEquals(RiskLevel.MEDIUM, assessment.getLevel());
        assertFalse(assessment.getReasons().isEmpty());
    }
}