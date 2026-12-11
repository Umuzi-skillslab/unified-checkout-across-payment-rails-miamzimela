package com.paynestsystem.config;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.math.BigDecimal;
import java.time.Duration;

import org.junit.jupiter.api.Test;

class RiskPolicyTest {

    private static final BigDecimal MEDIUM = new BigDecimal("1000.00");
    private static final BigDecimal HIGH = new BigDecimal("5000.00");
    private static final Duration WINDOW = Duration.ofMinutes(5);

    @Test
    void defaultsHoldTheDocumentedNumbers() {
        RiskPolicy policy = RiskPolicy.defaults();

        assertEquals(new BigDecimal("10000.00"), policy.getMediumAmount());
        assertEquals(new BigDecimal("50000.00"), policy.getHighAmount());
        assertEquals(Duration.ofMinutes(10), policy.getVelocityWindow());
        assertEquals(3, policy.getMediumAttempts());
        assertEquals(5, policy.getHighAttempts());
    }

    @Test
    void mediumAmountMustBeGreaterThanZero() {
        assertThrows(IllegalArgumentException.class, () -> new RiskPolicy(null, HIGH, WINDOW, 3, 5));
        assertThrows(IllegalArgumentException.class, () -> new RiskPolicy(BigDecimal.ZERO, HIGH, WINDOW, 3, 5));
    }

    @Test
    void highAmountMustBeAboveMediumAmount() {
        assertThrows(IllegalArgumentException.class, () -> new RiskPolicy(MEDIUM, null, WINDOW, 3, 5));
        assertThrows(IllegalArgumentException.class, () -> new RiskPolicy(MEDIUM, MEDIUM, WINDOW, 3, 5));
        assertThrows(IllegalArgumentException.class, () -> new RiskPolicy(HIGH, MEDIUM, WINDOW, 3, 5));
    }

    @Test
    void velocityWindowMustBePositive() {
        assertThrows(IllegalArgumentException.class, () -> new RiskPolicy(MEDIUM, HIGH, null, 3, 5));
        assertThrows(IllegalArgumentException.class, () -> new RiskPolicy(MEDIUM, HIGH, Duration.ZERO, 3, 5));
        assertThrows(IllegalArgumentException.class, () -> new RiskPolicy(MEDIUM, HIGH, Duration.ofMinutes(-1), 3, 5));
    }

    @Test
    void mediumAttemptsMustBeAtLeastOne() {
        assertThrows(IllegalArgumentException.class, () -> new RiskPolicy(MEDIUM, HIGH, WINDOW, 0, 5));
    }

    @Test
    void highAttemptsMustBeAboveMediumAttempts() {
        assertThrows(IllegalArgumentException.class, () -> new RiskPolicy(MEDIUM, HIGH, WINDOW, 3, 3));
        assertThrows(IllegalArgumentException.class, () -> new RiskPolicy(MEDIUM, HIGH, WINDOW, 3, 2));
    }
}