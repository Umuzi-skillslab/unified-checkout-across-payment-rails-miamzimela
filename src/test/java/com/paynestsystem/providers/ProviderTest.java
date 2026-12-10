package com.paynestsystem.providers;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Instant;
import java.util.List;

import org.junit.jupiter.api.Test;

import com.paynestsystem.config.ProviderPolicy;
import com.paynestsystem.config.RoutingConfig;
import com.paynestsystem.domain.Transaction;

class ProviderTest {

    private final Instant now = Instant.parse("2026-12-02T10:00:00Z");
    private final RoutingConfig config = RoutingConfig.defaults();
    private final ProviderA providerA = new ProviderA(config);
    private final ProviderB providerB = new ProviderB(config);

    private Transaction transaction(String amount, String bank) {
        return new Transaction(amount, bank, now);
    }

    @Test
    void providerNamesMatchTheConfig() {
        assertEquals("ProviderA", providerA.getName());
        assertEquals("ProviderB", providerB.getName());
        assertEquals(List.of(providerA.getName(), providerB.getName()), config.getProviderPriority());
    }

    @Test
    void providersStartAvailable() {
        assertTrue(providerA.isAvailable());
        assertTrue(providerB.isAvailable());
    }

    @Test
    void providerCanBeTakenDownAndBroughtBack() {
        providerA.setAvailable(false);
        assertFalse(providerA.isAvailable());

        providerA.setAvailable(true);
        assertTrue(providerA.isAvailable());
    }

    @Test
    void providerAcceptsSupportedBankWithinItsRange() {
        assertTrue(providerA.process(transaction("100.00", "FNB")));
        assertTrue(providerB.process(transaction("2500.00", "NEDBANK")));
    }

    @Test
    void providerAcceptsAmountsExactlyOnItsPreferredLimits() {
        assertTrue(providerA.process(transaction("5000.00", "FNB")));
        assertTrue(providerB.process(transaction("2000.00", "FNB")));
    }

    @Test
    void providerProcessesWiderAmountsItWouldOnlyTakeAsABackup() {
        assertTrue(providerA.process(transaction("6000.00", "FNB")));
        assertTrue(providerB.process(transaction("100.00", "FNB")));
    }

    @Test
    void providerDeclinesAmountBeyondItsFallbackRange() {
        assertTrue(providerA.process(transaction("10000.00", "FNB")));
        assertFalse(providerA.process(transaction("10000.01", "FNB")));
    }

    @Test
    void providerDeclinesBankItDoesNotSupport() {
        assertFalse(providerA.process(transaction("100.00", "NEDBANK")));
        assertFalse(providerB.process(transaction("2500.00", "CAPITEC")));
    }

    @Test
    void providerThatIsDownThrowsInsteadOfDeclining() {
        providerA.setAvailable(false);

        assertThrows(ProviderUnavailableException.class,
                () -> providerA.process(transaction("100.00", "FNB")));
    }

    @Test
    void providerAcceptsTransactionsAgainOnceBackUp() {
        providerA.setAvailable(false);
        providerA.setAvailable(true);

        assertTrue(providerA.process(transaction("100.00", "FNB")));
    }

    @Test
    void nullTransactionIsRejected() {
        assertThrows(IllegalArgumentException.class, () -> providerA.process(null));
    }

    @Test
    void providerNeedsItsPolicyInTheConfig() {
        ProviderPolicy onlyB = config.findPolicy("ProviderB").orElseThrow();
        ProviderPolicy onlyA = config.findPolicy("ProviderA").orElseThrow();

        assertThrows(IllegalArgumentException.class,
                () -> new ProviderA(new RoutingConfig(List.of(onlyB))));
        assertThrows(IllegalArgumentException.class,
                () -> new ProviderB(new RoutingConfig(List.of(onlyA))));
    }
}