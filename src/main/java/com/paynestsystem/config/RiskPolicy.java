package com.paynestsystem.config;

import java.math.BigDecimal;
import java.time.Duration;

/**
 * The numbers behind every risk label: amount tiers, and how many earlier attempts
 * from one bank inside the look-back window make a payment worth a closer look.
 */
public class RiskPolicy {

    private final BigDecimal mediumAmount;
    private final BigDecimal highAmount;
    private final Duration velocityWindow;
    private final int mediumAttempts;
    private final int highAttempts;

    public RiskPolicy(
            BigDecimal mediumAmount,
            BigDecimal highAmount,
            Duration velocityWindow,
            int mediumAttempts,
            int highAttempts) {
        if (mediumAmount == null || mediumAmount.signum() <= 0) {
            throw new IllegalArgumentException("Medium amount threshold must be greater than zero.");
        }
        if (highAmount == null || highAmount.compareTo(mediumAmount) <= 0) {
            throw new IllegalArgumentException("High amount threshold must be above the medium threshold.");
        }
        if (velocityWindow == null || velocityWindow.isZero() || velocityWindow.isNegative()) {
            throw new IllegalArgumentException("Velocity window must be a positive length of time.");
        }
        if (mediumAttempts < 1) {
            throw new IllegalArgumentException("Medium attempt threshold must be at least 1.");
        }
        if (highAttempts <= mediumAttempts) {
            throw new IllegalArgumentException("High attempt threshold must be above the medium threshold.");
        }
        this.mediumAmount = mediumAmount;
        this.highAmount = highAmount;
        this.velocityWindow = velocityWindow;
        this.mediumAttempts = mediumAttempts;
        this.highAttempts = highAttempts;
    }

    public BigDecimal getMediumAmount() {
        return mediumAmount;
    }

    public BigDecimal getHighAmount() {
        return highAmount;
    }

    public Duration getVelocityWindow() {
        return velocityWindow;
    }

    public int getMediumAttempts() {
        return mediumAttempts;
    }

    public int getHighAttempts() {
        return highAttempts;
    }

    /**
     * The policy PayNest runs with today. Every number here is a business decision,
     * so change it here and nowhere else.
     */
    public static RiskPolicy defaults() {
        // R10,000 and above gets a closer look, R50,000 and above is reviewed first.
        // Three quick attempts from one bank is unusual, five is a pattern.
        return new RiskPolicy(
                new BigDecimal("10000.00"),
                new BigDecimal("50000.00"),
                Duration.ofMinutes(10),
                3,
                5);
    }
}