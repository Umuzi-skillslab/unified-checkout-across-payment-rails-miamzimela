package com.paynestsystem.routing;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Set;

import org.junit.jupiter.api.Test;

import com.paynestsystem.config.ProviderPolicy;
import com.paynestsystem.config.RoutingConfig;
import com.paynestsystem.domain.Transaction;
import com.paynestsystem.providers.PaymentProvider;
import com.paynestsystem.providers.ProviderA;
import com.paynestsystem.providers.ProviderB;
import com.paynestsystem.rules.AmountRoutingRule;
import com.paynestsystem.rules.BankSupportRule;
import com.paynestsystem.rules.FallbackRule;
import com.paynestsystem.rules.RoutingRule;
import com.paynestsystem.rules.RoutingRules;

class DefaultRoutingEngineTest {

    private final Instant now = Instant.parse("2026-12-02T10:00:00Z");
    private final RoutingConfig config = RoutingConfig.defaults();
    private final ProviderA providerA = new ProviderA(config);
    private final ProviderB providerB = new ProviderB(config);
    private final List<PaymentProvider> providers = List.of(providerA, providerB);
    private final DefaultRoutingEngine engine =
            new DefaultRoutingEngine(RoutingRules.forConfig(config), providers);

    private Transaction tx(String amount, String bank) {
        return new Transaction(amount, bank, now);
    }

    @Test
    void lowAmountGoesToProviderA() {
        RouteDecision decision = engine.route(tx("100.00", "FNB"));

        assertSame(providerA, decision.getSelectedProvider());
        assertFalse(decision.isFallbackUsed());
        assertEquals("ProviderA chosen: it passed BankSupport[ProviderA], Amount[ProviderA] and is available.",
                decision.getReason());
        assertEquals(
                List.of("BankSupport[ProviderA]", "BankSupport[ProviderB]", "Amount[ProviderA]", "Amount[ProviderB]"),
                decision.getAppliedRules());
    }

    @Test
    void largeAmountGoesToProviderB() {
        RouteDecision decision = engine.route(tx("10000.00", "FNB"));

        assertSame(providerB, decision.getSelectedProvider());
        assertFalse(decision.isFallbackUsed());
        assertEquals("ProviderB chosen: it passed BankSupport[ProviderB], Amount[ProviderB] and is available.",
                decision.getReason());
    }

    @Test
    void tieBetweenProvidersIsWonByTheOneListedFirst() {
        RouteDecision decision = engine.route(tx("3500.00", "FNB"));

        assertSame(providerA, decision.getSelectedProvider());
        assertFalse(decision.isFallbackUsed());
        assertTrue(decision.getReason().contains("ProviderA chosen over ProviderB"));
        assertTrue(decision.getReason().contains("tie-break"));
    }

    @Test
    void providerAKeepsAmountsUpToItsLimitAndProviderBTakesOverAbove() {
        assertSame(providerA, engine.route(tx("5000.00", "FNB")).getSelectedProvider());
        assertSame(providerB, engine.route(tx("5000.01", "FNB")).getSelectedProvider());
    }

    @Test
    void providerBStartsAtItsMinimumAndFallsBackJustBelowIt() {
        RouteDecision atMinimum = engine.route(tx("2000.00", "NEDBANK"));
        RouteDecision belowMinimum = engine.route(tx("1999.99", "NEDBANK"));

        assertSame(providerB, atMinimum.getSelectedProvider());
        assertFalse(atMinimum.isFallbackUsed());
        assertSame(providerB, belowMinimum.getSelectedProvider());
        assertTrue(belowMinimum.isFallbackUsed());
    }

    @Test
    void unsupportedBankHasNoProviderAndNoFallback() {
        RouteDecision decision = engine.route(tx("100.00", "TYMEBANK"));

        assertNull(decision.getSelectedProvider());
        assertFalse(decision.isFallbackUsed());
        assertEquals("No provider chosen: no provider supports bank TYMEBANK.", decision.getReason());
        assertFalse(decision.getAppliedRules().contains("Fallback[ProviderA]"));
        assertFalse(decision.getAppliedRules().contains("Fallback[ProviderB]"));
    }

    @Test
    void supportedBankWithNoQualifyingProviderUsesFallback() {
        RouteDecision decision = engine.route(tx("6000.00", "CAPITEC"));

        assertSame(providerA, decision.getSelectedProvider());
        assertTrue(decision.isFallbackUsed());
        assertEquals("Fallback used: no primary provider qualified "
                + "(ProviderA: failed Amount[ProviderA]; ProviderB: failed BankSupport[ProviderB]). "
                + "ProviderA chosen as fallback: its fallback rule matched and it is available. "
                + "Note: ProviderA did not pass Amount[ProviderA], so it may still decline this payment when processed.",
                decision.getReason());
        assertEquals(
                List.of("BankSupport[ProviderA]", "BankSupport[ProviderB]", "Amount[ProviderA]", "Amount[ProviderB]",
                        "Fallback[ProviderA]", "Fallback[ProviderB]"),
                decision.getAppliedRules());
    }

    @Test
    void providerThatIsDownIsSkippedAndTheFallbackTakesOver() {
        providerA.setAvailable(false);

        RouteDecision decision = engine.route(tx("100.00", "FNB"));

        assertSame(providerB, decision.getSelectedProvider());
        assertTrue(decision.isFallbackUsed());
        assertEquals("Fallback used: no primary provider qualified "
                + "(ProviderA: unavailable; ProviderB: failed Amount[ProviderB]). "
                + "ProviderB chosen as fallback: its fallback rule matched and it is available. "
                + "Note: ProviderB did not pass Amount[ProviderB], so it may still decline this payment when processed.",
                decision.getReason());
    }

    @Test
    void fallbackReasonWarnsThatTheChosenProviderMayDecline() {
        RouteDecision decision = engine.route(tx("6000.00", "CAPITEC"));

        assertTrue(decision.getReason().contains("Note: ProviderA did not pass Amount[ProviderA]"));
        assertTrue(decision.getReason().contains("may still decline"));
    }

    @Test
    void aPrimaryChoiceHasNoOutOfRangeNote() {
        RouteDecision decision = engine.route(tx("100.00", "FNB"));

        assertFalse(decision.getReason().contains("Note:"));
    }

    @Test
    void providerThatIsDownDoesNotBlockAnotherQualifyingProvider() {
        providerA.setAvailable(false);

        RouteDecision decision = engine.route(tx("3500.00", "FNB"));

        assertSame(providerB, decision.getSelectedProvider());
        assertFalse(decision.isFallbackUsed());
        assertEquals("ProviderB chosen: it passed BankSupport[ProviderB], Amount[ProviderB] and is available.",
                decision.getReason());
    }

    @Test
    void whenEveryProviderIsDownNothingIsChosenAndNoFallbackIsUsed() {
        providerA.setAvailable(false);
        providerB.setAvailable(false);

        RouteDecision decision = engine.route(tx("100.00", "FNB"));

        assertNull(decision.getSelectedProvider());
        assertFalse(decision.isFallbackUsed());
        assertTrue(decision.getReason().contains("no fallback provider is available"));
    }

    @Test
    void rulesRunInPriorityOrderWhateverOrderTheyAreGiven() {
        List<RoutingRule> rules = new ArrayList<>(RoutingRules.forConfig(config));
        Collections.reverse(rules);
        DefaultRoutingEngine reversed = new DefaultRoutingEngine(rules, providers);

        RouteDecision decision = reversed.route(tx("100.00", "FNB"));

        assertSame(providerA, decision.getSelectedProvider());
        assertEquals(
                List.of("BankSupport[ProviderB]", "BankSupport[ProviderA]", "Amount[ProviderB]", "Amount[ProviderA]"),
                decision.getAppliedRules());
    }

    @Test
    void tieBreakFollowsTheOrderOfTheProviderList() {
        DefaultRoutingEngine swapped =
                new DefaultRoutingEngine(RoutingRules.forConfig(config), List.of(providerB, providerA));

        RouteDecision decision = swapped.route(tx("3500.00", "FNB"));

        assertSame(providerB, decision.getSelectedProvider());
    }

    @Test
    void changingTheConfigChangesTheRouting() {
        ProviderPolicy smallA = new ProviderPolicy("ProviderA", BigDecimal.ZERO, new BigDecimal("1000.00"), Set.of("FNB"));
        ProviderPolicy bigB = new ProviderPolicy("ProviderB", new BigDecimal("500.00"), null, Set.of("FNB"));
        RoutingConfig custom = new RoutingConfig(List.of(smallA, bigB));
        DefaultRoutingEngine customEngine = new DefaultRoutingEngine(
                RoutingRules.forConfig(custom),
                List.of(new ProviderA(custom), new ProviderB(custom)));

        assertEquals("ProviderA", customEngine.route(tx("750.00", "FNB")).getSelectedProvider().getName());
        assertEquals("ProviderB", customEngine.route(tx("1500.00", "FNB")).getSelectedProvider().getName());
        // Under the default policy the same R1500.00 goes to Provider A
        assertSame(providerA, engine.route(tx("1500.00", "FNB")).getSelectedProvider());
    }

    @Test
    void bankNamesAreMatchedIgnoringCase() {
        RouteDecision decision = engine.route(tx("100.00", "fnb"));

        assertSame(providerA, decision.getSelectedProvider());
    }

    @Test
    void onlyBankSupportRulesAreBankChecks() {
        ProviderPolicy policy = config.findPolicy("ProviderA").orElseThrow();

        assertTrue(new BankSupportRule(10, policy).isBankCheck());
        assertFalse(new AmountRoutingRule(20, policy).isBankCheck());
        assertFalse(new FallbackRule(90, policy).isBankCheck());
    }

    @Test
    void engineNeedsAtLeastOneRule() {
        assertThrows(IllegalArgumentException.class, () -> new DefaultRoutingEngine(List.of(), providers));
    }

    @Test
    void engineNeedsAtLeastOneProvider() {
        assertThrows(IllegalArgumentException.class,
                () -> new DefaultRoutingEngine(RoutingRules.forConfig(config), List.of()));
    }

    @Test
    void engineRejectsANullRule() {
        List<RoutingRule> rules = new ArrayList<>(RoutingRules.forConfig(config));
        rules.add(null);

        assertThrows(IllegalArgumentException.class, () -> new DefaultRoutingEngine(rules, providers));
    }

    @Test
    void engineRejectsRulesForAProviderThatIsNotWired() {
        assertThrows(IllegalArgumentException.class,
                () -> new DefaultRoutingEngine(RoutingRules.forConfig(config), List.of(providerA)));
    }

    @Test
    void engineRejectsDuplicateProviders() {
        assertThrows(IllegalArgumentException.class,
                () -> new DefaultRoutingEngine(RoutingRules.forConfig(config), List.of(providerA, providerA)));
    }

    @Test
    void engineRejectsAProviderWithNoBankRule() {
        ProviderPolicy policyA = config.findPolicy("ProviderA").orElseThrow();
        ProviderPolicy policyB = config.findPolicy("ProviderB").orElseThrow();
        List<RoutingRule> rules = List.of(new AmountRoutingRule(20, policyA), new AmountRoutingRule(20, policyB));

        assertThrows(IllegalArgumentException.class, () -> new DefaultRoutingEngine(rules, providers));
    }

    @Test
    void routingANullTransactionIsRejected() {
        assertThrows(IllegalArgumentException.class, () -> engine.route(null));
    }
}