package com.paynestsystem.rules;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Set;

import org.junit.jupiter.api.Test;

import com.paynestsystem.config.ProviderPolicy;
import com.paynestsystem.config.RoutingConfig;
import com.paynestsystem.domain.Transaction;

class RoutingRulesTest {

    private final Instant now = Instant.parse("2026-12-02T10:00:00Z");
    private final RoutingConfig config = RoutingConfig.defaults();
    private final ProviderPolicy policyA = config.findPolicy("ProviderA").orElseThrow();
    private final ProviderPolicy policyB = config.findPolicy("ProviderB").orElseThrow();

    private Transaction transaction(String amount, String bank) {
        return new Transaction(amount, bank, now);
    }

    @Test
    void bankRuleMatchesBanksTheProviderSupports() {
        RoutingRule rule = new BankSupportRule(10, policyA);

        assertTrue(rule.matches(transaction("100.00", "FNB")));
        assertFalse(rule.matches(transaction("100.00", "NEDBANK")));
    }

    @Test
    void bankRuleIgnoresCaseAndSpaces() {
        RoutingRule rule = new BankSupportRule(10, policyA);

        assertTrue(rule.matches(transaction("100.00", "fnb")));
        assertTrue(rule.matches(transaction("100.00", "  Absa ")));
    }

    @Test
    void amountRuleForProviderAStopsAtItsLimit() {
        RoutingRule rule = new AmountRoutingRule(20, policyA);

        assertTrue(rule.matches(transaction("5000.00", "FNB")));
        assertFalse(rule.matches(transaction("5000.01", "FNB")));
    }

    @Test
    void amountRuleForProviderBStartsAtItsMinimumWithNoUpperLimit() {
        RoutingRule rule = new AmountRoutingRule(20, policyB);

        assertFalse(rule.matches(transaction("1999.99", "FNB")));
        assertTrue(rule.matches(transaction("2000.00", "FNB")));
        assertTrue(rule.matches(transaction("1000000.00", "FNB")));
    }

    @Test
    void fallbackRuleUsesTheFallbackRangeNotThePrimaryRange() {
        RoutingRule rule = new FallbackRule(90, policyA);

        assertTrue(rule.matches(transaction("6000.00", "FNB")));
        assertTrue(rule.matches(transaction("10000.00", "FNB")));
        assertFalse(rule.matches(transaction("10000.01", "FNB")));
    }

    @Test
    void fallbackRuleForProviderBTakesSmallAmountsAndHasNoUpperLimit() {
        RoutingRule rule = new FallbackRule(90, policyB);

        assertTrue(rule.matches(transaction("100.00", "FNB")));
        assertTrue(rule.matches(transaction("1000000.00", "FNB")));
    }

    @Test
    void fallbackRuleStillNeedsBankSupport() {
        RoutingRule rule = new FallbackRule(90, policyA);

        assertFalse(rule.matches(transaction("100.00", "NEDBANK")));
    }

    @Test
    void rulesReportTheirNameProviderAndPriority() {
        RoutingRule bank = new BankSupportRule(7, policyA);
        RoutingRule amount = new AmountRoutingRule(8, policyB);
        RoutingRule fallback = new FallbackRule(9, policyA);

        assertEquals("BankSupport[ProviderA]", bank.name());
        assertEquals("Amount[ProviderB]", amount.name());
        assertEquals("Fallback[ProviderA]", fallback.name());
        assertEquals("ProviderA", bank.providerName());
        assertEquals("ProviderB", amount.providerName());
        assertEquals(7, bank.priority());
        assertEquals(8, amount.priority());
        assertEquals(9, fallback.priority());
    }

    @Test
    void onlyTheFallbackRuleIsMarkedAsFallback() {
        assertFalse(new BankSupportRule(10, policyA).isFallback());
        assertFalse(new AmountRoutingRule(20, policyA).isFallback());
        assertTrue(new FallbackRule(90, policyA).isFallback());
    }

    @Test
    void ruleWithoutPolicyIsRejected() {
        assertThrows(IllegalArgumentException.class, () -> new BankSupportRule(10, null));
        assertThrows(IllegalArgumentException.class, () -> new AmountRoutingRule(20, null));
        assertThrows(IllegalArgumentException.class, () -> new FallbackRule(90, null));
    }

    @Test
    void factoryBuildsThreeRulesForEveryProvider() {
        List<RoutingRule> rules = RoutingRules.forConfig(config);

        assertEquals(6, rules.size());
        assertEquals(3, rules.stream().filter(rule -> rule.providerName().equals("ProviderA")).count());
        assertEquals(3, rules.stream().filter(rule -> rule.providerName().equals("ProviderB")).count());
    }

    @Test
    void factoryUsesThePrioritiesFromTheConfig() {
        for (RoutingRule rule : RoutingRules.forConfig(config)) {
            if (rule.isFallback()) {
                assertEquals(RoutingConfig.FALLBACK_PRIORITY, rule.priority());
            } else if (rule.name().startsWith("BankSupport")) {
                assertEquals(RoutingConfig.BANK_SUPPORT_PRIORITY, rule.priority());
            } else {
                assertEquals(RoutingConfig.AMOUNT_PRIORITY, rule.priority());
            }
        }
    }

    @Test
    void anotherProviderGetsItsRulesWithoutChangingTheFactory() {
        ProviderPolicy policyC = new ProviderPolicy("ProviderC", BigDecimal.ZERO, null, Set.of("TYMEBANK"));
        RoutingConfig withC = new RoutingConfig(List.of(policyA, policyB, policyC));

        List<RoutingRule> rules = RoutingRules.forConfig(withC);

        assertEquals(9, rules.size());
        assertTrue(rules.stream().anyMatch(rule -> rule.name().equals("BankSupport[ProviderC]")));
        assertTrue(rules.stream().anyMatch(rule -> rule.name().equals("Amount[ProviderC]")));
        assertTrue(rules.stream().anyMatch(rule -> rule.name().equals("Fallback[ProviderC]")));
    }

    @Test
    void factoryRejectsMissingConfig() {
        assertThrows(IllegalArgumentException.class, () -> RoutingRules.forConfig(null));
    }

    @Test
    void priorityOrderIsBankThenAmountThenFallback() {
        assertTrue(RoutingConfig.BANK_SUPPORT_PRIORITY < RoutingConfig.AMOUNT_PRIORITY);
        assertTrue(RoutingConfig.AMOUNT_PRIORITY < RoutingConfig.FALLBACK_PRIORITY);
    }
}