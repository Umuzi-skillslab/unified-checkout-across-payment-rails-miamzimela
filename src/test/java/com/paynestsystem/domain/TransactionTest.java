package com.paynestsystem.domain;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.math.BigDecimal;
import java.time.Instant;

import org.junit.jupiter.api.Test;

class TransactionTest {

    private final Instant now = Instant.parse("2026-12-02T10:00:00Z");

    @Test
    void amountIsKeptExactAtTwoDecimals() {
        Transaction transaction = new Transaction("100", "FNB", now);

        assertEquals(new BigDecimal("100.00"), transaction.getAmount());
    }

    @Test
    void extraTrailingZerosAreAccepted() {
        Transaction transaction = new Transaction("849.990", "FNB", now);

        assertEquals(new BigDecimal("849.99"), transaction.getAmount());
    }

    @Test
    void fractionOfACentIsRejected() {
        assertThrows(IllegalArgumentException.class, () -> new Transaction("10.005", "FNB", now));
    }

    @Test
    void zeroAmountIsRejected() {
        assertThrows(IllegalArgumentException.class, () -> new Transaction("0", "FNB", now));
    }

    @Test
    void negativeAmountIsRejected() {
        assertThrows(IllegalArgumentException.class, () -> new Transaction("-5.00", "FNB", now));
    }

    @Test
    void missingAmountIsRejected() {
        assertThrows(IllegalArgumentException.class,
                () -> new Transaction((BigDecimal) null, "FNB", now));
    }

    @Test
    void missingOrBlankBankIsRejected() {
        assertThrows(IllegalArgumentException.class, () -> new Transaction("50.00", null, now));
        assertThrows(IllegalArgumentException.class, () -> new Transaction("50.00", "   ", now));
    }

    @Test
    void missingTimestampIsRejected() {
        assertThrows(IllegalArgumentException.class, () -> new Transaction("50.00", "FNB", null));
    }

    @Test
    void bankNameIsTrimmed() {
        Transaction transaction = new Transaction("50.00", "  FNB ", now);

        assertEquals("FNB", transaction.getBank());
    }
}