package com.paynestsystem.risk;

/**
 * Coarse risk label for a transaction. The order matters: LOW is the lowest and
 * HIGH is the highest, so the higher of two levels is the one declared later.
 */
public enum RiskLevel {
    LOW,
    MEDIUM,
    HIGH
}