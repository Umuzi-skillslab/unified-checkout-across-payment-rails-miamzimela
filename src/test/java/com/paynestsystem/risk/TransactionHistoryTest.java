package com.paynestsystem.risk;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.time.Instant;

import org.junit.jupiter.api.Test;

import com.paynestsystem.domain.Transaction;

class TransactionHistoryTest {

    private final Instant now = Instant.parse("2026-12-02T10:00:00Z");
    private final TransactionHistory history = new TransactionHistory();

    private void record(String bank, long secondsBeforeNow) {
        history.record(new Transaction("50.00", bank, now.minusSeconds(secondsBeforeNow)));
    }

    @Test
    void startsEmpty() {
        assertEquals(0, history.size());
        assertEquals(0, history.countAttempts("FNB", now.minusSeconds(600), now));
    }

    @Test
    void countsOnlyTheRequestedBank() {
        record("FNB", 0);
        record("FNB", 30);
        record("ABSA", 30);

        assertEquals(2, history.countAttempts("FNB", now.minusSeconds(600), now));
        assertEquals(1, history.countAttempts("ABSA", now.minusSeconds(600), now));
    }

    @Test
    void bothEndsOfTheWindowAreInclusive() {
        record("FNB", 600);
        record("FNB", 0);

        assertEquals(2, history.countAttempts("FNB", now.minusSeconds(600), now));

        record("FNB", 601);
        record("FNB", -1);

        assertEquals(2, history.countAttempts("FNB", now.minusSeconds(600), now));
    }

    @Test
    void bankMatchingIgnoresCaseAndSpaces() {
        record("fnb", 10);

        assertEquals(1, history.countAttempts("  FNB ", now.minusSeconds(600), now));
    }

    @Test
    void nullTransactionIsRejected() {
        assertThrows(IllegalArgumentException.class, () -> history.record(null));
    }
}