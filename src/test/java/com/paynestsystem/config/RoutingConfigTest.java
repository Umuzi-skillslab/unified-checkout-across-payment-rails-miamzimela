package com.paynestsystem.config;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.math.BigDecimal;
import java.util.List;
import java.util.Set;

import org.junit.jupiter.api.Test;

class RoutingConfigTest {

    private final RoutingConfig config = RoutingConfig.defaults();
    private final ProviderPolicy providerA = config.findPolicy("ProviderA").orElseThrow();
    private final ProviderPolicy providerB = config.findPolicy("ProviderB").orElseThrow();

    @Test
    void providersAreListedInTieBreakOrder() {
        assertEquals(List.of("ProviderA", "ProviderB"), config.getProviderPriority());
    }

    @Test
    void providerAAcceptsUpToAndIncludingFiveThousand() {
        assertTrue(providerA.acceptsAmount(new BigDecimal("5000.00")));
        assertFalse(providerA.acceptsAmount(new BigDecimal("5000.01")));
    }

    @Test
    void providerBAcceptsFromTwoThousandWithNoUpperLimit() {
        assertFalse(providerB.acceptsAmount(new BigDecimal("1999.99")));
        assertTrue(providerB.acceptsAmount(new BigDecimal("2000.00")));
        assertTrue(providerB.acceptsAmount(new BigDecimal("1000000.00")));
    }

    @Test
    void bothProvidersQualifyBetweenTwoAndFiveThousand() {
        BigDecimal amount = new BigDecimal("3500.00");

        assertTrue(providerA.acceptsAmount(amount));
        assertTrue(providerB.acceptsAmount(amount));
    }

    @Test
    void bankMatchingIgnoresCaseAndSpaces() {
        assertTrue(providerA.supportsBank("fnb"));
        assertTrue(providerA.supportsBank("  Absa "));
    }

    @Test
    void eachProviderSupportsOnlyItsOwnBanks() {
        assertTrue(providerA.supportsBank("CAPITEC"));
        assertFalse(providerB.supportsBank("CAPITEC"));
        assertTrue(providerB.supportsBank("NEDBANK"));
        assertFalse(providerA.supportsBank("NEDBANK"));
    }

    @Test
    void missingOrBlankBankIsNeverSupported() {
        assertFalse(providerA.supportsBank(null));
        assertFalse(providerA.supportsBank("   "));
    }

    @Test
    void bankSupportedByAnyProviderIsFound() {
        assertTrue(config.isBankSupportedByAny("CAPITEC"));
        assertTrue(config.isBankSupportedByAny("Standard Bank"));
        assertFalse(config.isBankSupportedByAny("TYMEBANK"));
    }

    @Test
    void emptyPolicyListIsRejected() {
        assertThrows(IllegalArgumentException.class, () -> new RoutingConfig(List.of()));
    }

    @Test
    void duplicateProviderNamesAreRejected() {
        ProviderPolicy first = new ProviderPolicy("ProviderX", BigDecimal.ZERO, null, Set.of("FNB"));
        ProviderPolicy second = new ProviderPolicy("ProviderX", BigDecimal.ZERO, null, Set.of("ABSA"));

        assertThrows(IllegalArgumentException.class, () -> new RoutingConfig(List.of(first, second)));
    }

    @Test
    void maximumBelowMinimumIsRejected() {
        assertThrows(IllegalArgumentException.class,
                () -> new ProviderPolicy("ProviderX", new BigDecimal("100"), new BigDecimal("50"), Set.of("FNB")));
    }

    @Test
    void providerWithoutBanksIsRejected() {
        assertThrows(IllegalArgumentException.class,
                () -> new ProviderPolicy("ProviderX", BigDecimal.ZERO, null, Set.of()));
    }

    @Test
    void blankProviderNameIsRejected() {
        assertThrows(IllegalArgumentException.class,
                () -> new ProviderPolicy("  ", BigDecimal.ZERO, null, Set.of("FNB")));
    }
}