package com.paynestsystem.rules;

import java.util.ArrayList;
import java.util.List;

import com.paynestsystem.config.ProviderPolicy;
import com.paynestsystem.config.RoutingConfig;

/**
 * The one place that turns provider policies into rules. Every provider in the
 * config gets a bank rule, an amount rule and a fallback rule, so signing a new
 * provider means adding its policy to the config and nothing here changes.
 */
public final class RoutingRules {

    private RoutingRules() {
    }

    public static List<RoutingRule> forConfig(RoutingConfig config) {
        if (config == null) {
            throw new IllegalArgumentException("Routing config must be provided.");
        }

        List<RoutingRule> rules = new ArrayList<>();
        for (ProviderPolicy policy : config.getPolicies()) {
            rules.add(new BankSupportRule(RoutingConfig.BANK_SUPPORT_PRIORITY, policy));
            rules.add(new AmountRoutingRule(RoutingConfig.AMOUNT_PRIORITY, policy));
            rules.add(new FallbackRule(RoutingConfig.FALLBACK_PRIORITY, policy));
        }
        return rules;
    }
}