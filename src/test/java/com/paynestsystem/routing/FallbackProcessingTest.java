package com.paynestsystem.routing;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Instant;
import java.util.List;

import org.junit.jupiter.api.Test;

import com.paynestsystem.config.RoutingConfig;
import com.paynestsystem.domain.Transaction;
import com.paynestsystem.providers.PaymentProvider;
import com.paynestsystem.providers.ProviderA;
import com.paynestsystem.providers.ProviderB;
import com.paynestsystem.rules.RoutingRules;

class FallbackProcessingTest {

    private final Instant now = Instant.parse("2026-12-02T10:00:00Z");
    private final RoutingConfig config = RoutingConfig.defaults();
    private final ProviderA providerA = new ProviderA(config);
    private final ProviderB providerB = new ProviderB(config);
    private final DefaultRoutingEngine engine =
            new DefaultRoutingEngine(RoutingRules.forConfig(config), List.of(providerA, providerB));

    private Transaction tx(String amount, String bank) {
        return new Transaction(amount, bank, now);
    }

    @Test
    void fallbackRoutedTransactionCanBeProcessedByTheChosenProvider() {
        Transaction transaction = tx("6000.00", "CAPITEC");

        RouteDecision decision = engine.route(transaction);

        assertTrue(decision.isFallbackUsed());
        assertSame(providerA, decision.getSelectedProvider());
        assertTrue(decision.getSelectedProvider().process(transaction));
    }

    @Test
    void fallbackWhenAProviderIsDownCanBeProcessedByTheOtherProvider() {
        providerA.setAvailable(false);
        Transaction transaction = tx("100.00", "FNB");

        RouteDecision decision = engine.route(transaction);

        assertTrue(decision.isFallbackUsed());
        assertSame(providerB, decision.getSelectedProvider());
        assertTrue(decision.getSelectedProvider().process(transaction));
    }

    @Test
    void amountExactlyAtTheFallbackLimitStillFallsBack() {
        Transaction transaction = tx("10000.00", "CAPITEC");

        RouteDecision decision = engine.route(transaction);

        assertTrue(decision.isFallbackUsed());
        assertSame(providerA, decision.getSelectedProvider());
        assertTrue(decision.getSelectedProvider().process(transaction));
    }

    @Test
    void amountBeyondEveryFallbackRangeGetsNoProviderAndNoFallback() {
        RouteDecision decision = engine.route(tx("10000.01", "CAPITEC"));

        assertNull(decision.getSelectedProvider());
        assertFalse(decision.isFallbackUsed());
        assertTrue(decision.getReason().contains("no fallback provider could take it"));
        assertTrue(decision.getAppliedRules().contains("Fallback[ProviderA]"));
    }

    @Test
    void noRouteEndsOnAProviderThatWouldDecline() {
        String[] amounts = {"0.01", "1999.99", "2000.00", "5000.00", "5000.01",
                "9999.99", "10000.00", "10000.01", "50000.00", "1000000.00"};
        String[] banks = {"FNB", "ABSA", "CAPITEC", "NEDBANK", "STANDARD BANK", "TYMEBANK"};
        boolean[] states = {true, false};

        for (boolean aUp : states) {
            for (boolean bUp : states) {
                providerA.setAvailable(aUp);
                providerB.setAvailable(bUp);
                for (String bank : banks) {
                    for (String amount : amounts) {
                        Transaction transaction = tx(amount, bank);
                        RouteDecision decision = engine.route(transaction);
                        PaymentProvider chosen = decision.getSelectedProvider();

                        if (chosen == null) {
                            assertFalse(decision.isFallbackUsed(),
                                    "No provider chosen for " + transaction + " but fallbackUsed is true");
                        } else {
                            assertTrue(chosen.process(transaction),
                                    "Routed " + transaction + " to " + chosen + " but it would decline it");
                        }
                    }
                }
            }
        }
    }
}