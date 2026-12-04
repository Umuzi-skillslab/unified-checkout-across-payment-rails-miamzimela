package com.paynestsystem.app;

import java.time.Instant;
import java.util.List;

import com.paynestsystem.config.RoutingConfig;
import com.paynestsystem.domain.Transaction;
import com.paynestsystem.providers.ProviderA;
import com.paynestsystem.providers.ProviderB;
import com.paynestsystem.risk.BasicRiskEvaluator;
import com.paynestsystem.routing.DecisionLogger;
import com.paynestsystem.routing.DefaultRoutingEngine;
import com.paynestsystem.routing.RoutingService;
import com.paynestsystem.rules.RoutingRules;

/**
 * Runs four routing scenarios and prints one audit line for each.
 * Run it with: mvn compile exec:java "-Dexec.mainClass=com.paynestsystem.app.RoutingDemo"
 */
public class RoutingDemo {

    public static void main(String[] args) {
        RoutingConfig config = RoutingConfig.defaults();
        ProviderA providerA = new ProviderA(config);
        ProviderB providerB = new ProviderB(config);
        BasicRiskEvaluator risk = new BasicRiskEvaluator();

        RoutingService service = new RoutingService(
                new DefaultRoutingEngine(RoutingRules.forConfig(config), List.of(providerA, providerB)),
                risk,
                risk.getHistory(),
                new DecisionLogger());

        // A fixed time keeps the output the same on every run
        Instant now = Instant.parse("2026-12-02T10:00:00Z");

        System.out.println("Scenario 1: low amount, expect ProviderA and no fallback");
        service.handle(new Transaction("100.00", "FNB", now));

        System.out.println();
        System.out.println("Scenario 2: unsupported bank, expect no provider and no fallback");
        service.handle(new Transaction("100.00", "TYMEBANK", now));

        System.out.println();
        System.out.println("Scenario 3: supported bank but no provider qualifies, expect the fallback");
        service.handle(new Transaction("6000.00", "CAPITEC", now));

        System.out.println();
        System.out.println("Scenario 4: Provider A is down, expect the fallback to Provider B");
        providerA.setAvailable(false);
        service.handle(new Transaction("100.00", "FNB", now));
        providerA.setAvailable(true);
    }
}