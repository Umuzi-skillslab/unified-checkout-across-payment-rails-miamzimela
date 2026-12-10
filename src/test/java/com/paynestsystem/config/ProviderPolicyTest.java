package com.paynestsystem.config;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.math.BigDecimal;
import java.util.Set;

import org.junit.jupiter.api.Test;

class ProviderPolicyTest {

    private static final Set<String> BANKS = Set.of("FNB");

    private final RoutingConfig config = RoutingConfig.defaults();
    private final ProviderPolicy policyA = config.findPolicy("ProviderA").orElseThrow();
    private final ProviderPolicy policyB = config.findPolicy("ProviderB").orElseThrow();

    @Test
    void fourArgumentConstructorGivesNoWiderFallbackRange() {
        ProviderPolicy policy = new ProviderPolicy("ProviderX", BigDecimal.ZERO, new BigDecimal("100.00"), BANKS);

        assertTrue(policy.acceptsFallbackAmount(new BigDecimal("100.00")));
        assertFalse(policy.acceptsFallbackAmount(new BigDecimal("100.01")));
    }

    @Test
    void providerAFallbackRangeIsWiderThanItsPrimaryRange() {
        assertFalse(policyA.acceptsAmount(new BigDecimal("5000.01")));
        assertTrue(policyA.acceptsFallbackAmount(new BigDecimal("5000.01")));
        assertTrue(policyA.acceptsFallbackAmount(new BigDecimal("10000.00")));
        assertFalse(policyA.acceptsFallbackAmount(new BigDecimal("10000.01")));
    }

    @Test
    void providerBFallbackRangeStartsAtZeroWithNoUpperLimit() {
        assertFalse(policyB.acceptsAmount(new BigDecimal("100.00")));
        assertTrue(policyB.acceptsFallbackAmount(new BigDecimal("0.01")));
        assertTrue(policyB.acceptsFallbackAmount(new BigDecimal("100.00")));
        assertTrue(policyB.acceptsFallbackAmount(new BigDecimal("1000000.00")));
    }

    @Test
    void fallbackRangeAccessorsReturnTheConfiguredValues() {
        assertEquals(0, BigDecimal.ZERO.compareTo(policyA.getFallbackMinAmount()));
        assertEquals(0, new BigDecimal("10000.00").compareTo(policyA.getFallbackMaxAmount()));
        assertNull(policyB.getFallbackMaxAmount());
    }

    @Test
    void fallbackMinimumAbovePrimaryMinimumIsRejected() {
        assertThrows(IllegalArgumentException.class, () -> new ProviderPolicy(
                "ProviderX", new BigDecimal("100"), new BigDecimal("500"),
                new BigDecimal("200"), new BigDecimal("600"), BANKS));
    }

    @Test
    void fallbackMaximumBelowPrimaryMaximumIsRejected() {
        assertThrows(IllegalArgumentException.class, () -> new ProviderPolicy(
                "ProviderX", new BigDecimal("100"), new BigDecimal("500"),
                new BigDecimal("50"), new BigDecimal("400"), BANKS));
    }

    @Test
    void noUpperLimitInPrimaryRangeNeedsNoUpperLimitInFallbackRange() {
        assertThrows(IllegalArgumentException.class, () -> new ProviderPolicy(
                "ProviderX", new BigDecimal("100"), null,
                new BigDecimal("50"), new BigDecimal("1000"), BANKS));
    }

    @Test
    void negativeFallbackMinimumIsRejected() {
        assertThrows(IllegalArgumentException.class, () -> new ProviderPolicy(
                "ProviderX", BigDecimal.ZERO, new BigDecimal("500"),
                new BigDecimal("-1"), new BigDecimal("600"), BANKS));
    }

    @Test
    void missingFallbackMinimumIsRejected() {
        assertThrows(IllegalArgumentException.class, () -> new ProviderPolicy(
                "ProviderX", BigDecimal.ZERO, new BigDecimal("500"),
                null, new BigDecimal("600"), BANKS));
    }
}