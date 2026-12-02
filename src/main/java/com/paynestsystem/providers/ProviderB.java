package com.paynestsystem.providers;

import com.paynestsystem.config.RoutingConfig;

/**
 * Simulated Provider B, which takes larger payments for more banks. Its limits and
 * banks come from its entry in RoutingConfig.
 */
public class ProviderB extends BasePaymentProvider {

    public static final String NAME = "ProviderB";

    public ProviderB(RoutingConfig config) {
        super(policyFor(config, NAME));
    }
}