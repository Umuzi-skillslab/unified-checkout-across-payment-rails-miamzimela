package com.paynestsystem.routing;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Instant;
import java.util.Arrays;
import java.util.List;

import org.junit.jupiter.api.Test;

import com.paynestsystem.config.ProviderPolicy;
import com.paynestsystem.config.RoutingConfig;
import com.paynestsystem.domain.Transaction;
import com.paynestsystem.providers.PaymentProvider;
import com.paynestsystem.providers.ProviderA;
import com.paynestsystem.providers.ProviderB;
import com.paynestsystem.rules.RoutingRules;

class ConfigWiringTest {

    private final Instant now = Instant.parse("2026-12-02T10:00:00Z");
    private final RoutingConfig config = RoutingConfig.defaults();
    private final ProviderPolicy policyA = config.findPolicy("ProviderA").orElseThrow();
    private final ProviderPolicy policyB = config.findPolicy("ProviderB").orElseThrow();
    private final ProviderA providerA = new ProviderA(config);
    private final ProviderB providerB = new ProviderB(config);

    private Transaction tx(String amount, String bank) {
        return new Transaction(amount, bank, now);
    }

    @Test
    void providersAreOrderedByTheConfigWhateverOrderTheyAreSupplied() {
        DefaultRoutingEngine engine = new DefaultRoutingEngine(config, List.of(providerB, providerA));

        // Config lists ProviderA first, so it wins the tie even though ProviderB was passed first
        assertSame(providerA, engine.route(tx("3500.00", "FNB")).getSelectedProvider());
    }

    @Test
    void changingTheConfigOrderChangesTheTieBreakAutomatically() {
        RoutingConfig bFirst = new RoutingConfig(List.of(policyB, policyA));
        ProviderA a = new ProviderA(bFirst);
        ProviderB b = new ProviderB(bFirst);

        // The providers are passed A then B, but the config now lists B first
        DefaultRoutingEngine engine = new DefaultRoutingEngine(bFirst, List.of(a, b));

        RouteDecision decision = engine.route(tx("3500.00", "FNB"));

        assertSame(b, decision.getSelectedProvider());
        assertTrue(decision.getReason().contains("ProviderB chosen over ProviderA"));
    }

    @Test
    void rulesAreBuiltFromTheSameConfig() {
        DefaultRoutingEngine engine = new DefaultRoutingEngine(config, List.of(providerA, providerB));

        RouteDecision decision = engine.route(tx("100.00", "FNB"));

        assertEquals(
                List.of("BankSupport[ProviderA]", "BankSupport[ProviderB]", "Amount[ProviderA]", "Amount[ProviderB]"),
                decision.getAppliedRules());
    }

    @Test
    void configWiringGivesTheSameDecisionsAsManualWiringInTheSameOrder() {
        DefaultRoutingEngine fromConfig = new DefaultRoutingEngine(config, List.of(providerA, providerB));
        DefaultRoutingEngine manual = new DefaultRoutingEngine(RoutingRules.forConfig(config), List.of(providerA, providerB));

        String[][] cases = {
                {"100.00", "FNB"}, {"3500.00", "FNB"}, {"6000.00", "CAPITEC"},
                {"10000.01", "CAPITEC"}, {"100.00", "TYMEBANK"}, {"20000.00", "NEDBANK"}};

        for (String[] c : cases) {
            RouteDecision expected = manual.route(tx(c[0], c[1]));
            RouteDecision actual = fromConfig.route(tx(c[0], c[1]));

            assertEquals(expected.getReason(), actual.getReason());
            assertEquals(expected.getAppliedRules(), actual.getAppliedRules());
            assertEquals(expected.isFallbackUsed(), actual.isFallbackUsed());
            assertSame(expected.getSelectedProvider(), actual.getSelectedProvider());
        }
    }

    @Test
    void aConfigPolicyWithNoProviderIsRejected() {
        IllegalArgumentException error = assertThrows(IllegalArgumentException.class,
                () -> new DefaultRoutingEngine(config, List.of(providerA)));

        assertTrue(error.getMessage().contains("ProviderB"));
    }

    @Test
    void aProviderWithNoConfigPolicyIsRejected() {
        RoutingConfig onlyA = new RoutingConfig(List.of(policyA));

        IllegalArgumentException error = assertThrows(IllegalArgumentException.class,
                () -> new DefaultRoutingEngine(onlyA, List.of(providerA, providerB)));

        assertTrue(error.getMessage().contains("ProviderB has no policy"));
    }

    @Test
    void duplicateProvidersAreRejected() {
        assertThrows(IllegalArgumentException.class,
                () -> new DefaultRoutingEngine(config, List.of(providerA, providerA, providerB)));
    }

    @Test
    void aMissingConfigIsRejected() {
        assertThrows(IllegalArgumentException.class,
                () -> new DefaultRoutingEngine((RoutingConfig) null, List.of(providerA, providerB)));
    }

    @Test
    void anEmptyOrNullProviderListIsRejected() {
        List<PaymentProvider> none = List.of();
        List<PaymentProvider> withNull = Arrays.asList(providerA, null);

        assertThrows(IllegalArgumentException.class, () -> new DefaultRoutingEngine(config, none));
        assertThrows(IllegalArgumentException.class, () -> new DefaultRoutingEngine(config, withNull));
        assertFalse(withNull.isEmpty());
    }
}