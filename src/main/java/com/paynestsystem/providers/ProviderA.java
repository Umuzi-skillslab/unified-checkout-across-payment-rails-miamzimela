package com.paynestsystem.providers;

import com.paynestsystem.config.RoutingConfig;

/**
 * Simulated Provider A, the cheap rail for small payments. Its limits and banks
 * come from its entry in RoutingConfig.
 */
public class ProviderA extends BasePaymentProvider {

    public static final String NAME = "ProviderA";

    public ProviderA(RoutingConfig config) {
        super(policyFor(config, NAME));
    }
}