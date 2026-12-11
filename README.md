## Running the demos

You need Java 21 and Apache Maven 3.6+. Run the commands from the project root (the folder containing `pom.xml`).

The order and checkout demo:

```bash
mvn compile exec:java
```

It builds an order, prints the invoice, then checks out with a card payment. The end of the output looks like this:

```
Processing card payment for R4798.29
Payment successful via CARD
Amount: R4798.29
Order 5001 completed.
```

To try another rail, change the payment line in `PayNestApplication.java` to `new EftPayment()` or `new WalletPayment("10000")`. The wallet needs an opening balance that covers the order total. Nothing else in the checkout changes.

The routing demo:

```bash
mvn compile exec:java@routing-demo
```

It runs four scenarios (a low amount, an unsupported bank, a fallback, and a provider that is down) and prints one audit line for each. Every line shows what each rule answered and why the risk label was given. The output is described in the Capstone 4 section below.

## Running the tests

```bash
mvn clean test
```

202 tests run. The payment tests cover all three rails, rejected amounts, the card limit and EFT minimum at their boundaries, an exact wallet balance, the full console output of a successful and a declined checkout, and totals with fractions of a cent. The domain tests cover order totals, an empty order, invalid quantities, and a missing product, customer, bank or timestamp. The routing and risk tests cover rule priority, the tie-break and the config order that decides it, a mismatch between the config and the providers, the fallback and its range, an unsupported bank, a provider that is down, the amount limits at R2,000 and R5,000, the fallback limit at R10,000, the risk thresholds at R10,000 and R50,000 and at 3 and 5 earlier attempts, the edges of the history window, the audit line word for word, and the four demo scenarios. One test routes 240 combinations of amount, bank and provider availability and checks that no route ends on a provider that would decline the payment. The boundary tests sit exactly on each threshold, so changing a number in the config turns a test red.

## Design notes: payment abstraction

Checkout is built against the PaymentMethod interface instead of one method with a branch for each payment type. CardPayment, EftPayment and WalletPayment each implement the interface and keep their own console messages and rules. OrderService.checkout and PaymentProcessor depend only on the PaymentMethod contract, so adding a rail such as BuyNowPayLaterPayment means writing one new class and wiring it in the demo, with no change to the order total calculation. A single large method using if/else or switch statements would have to be edited for every new rail, which risks breaking rails that already work.

Rules sit at two levels. The amount check (the amount must be greater than R0) and its rejection message are written once as default methods on PaymentMethod, so every rail inherits them. Each rail then adds a rule that only it needs: the card has a spending limit of R50000, EFT has a minimum of R10, and the wallet checks its balance and reduces it after a successful payment. These limits are example values for the demo. A rail answers a request with true or false, and a decline is a normal answer and not an error, so checkout simply reports that the order was not completed.

## Money handling

Order totals are exact BigDecimal values. The PaymentMethod contract takes a double, so OrderService.checkout converts the total in one place, and only after checking that it is a whole number of cents. A total with a fraction of a cent is refused and never reaches a rail, so the amount charged cannot silently differ from the order total. The wallet keeps its balance as a BigDecimal as well, and converts the incoming amount once when a payment is processed. The Capstone 4 classes use BigDecimal throughout and never convert to double.

## Class diagram: payment checkout

```
OrderService
+checkout(order, method: PaymentMethod): boolean
      |                       |
      | uses                  | takes
      v                       v
PaymentProcessor ------> <<interface>>
+processPayment(          PaymentMethod
  method, amount)         +processPayment(amount): boolean
                          +getPaymentType(): String
                          +isValidAmount(amount): boolean
                          +checkAmount(amount): boolean
                                   ^
                                   | implements
                       +-----------+-----------+
                       |           |           |
                 CardPayment  EftPayment  WalletPayment
                 -CARD_LIMIT  -EFT_MINIMUM -balance: BigDecimal
```

## Capstone 4: smart rails selection and transaction risk

PayNest sends each payment attempt to one of two processors, scores how risky it looks, and records why. A Transaction (an exact amount, a bank and a timestamp) goes into RoutingService, which scores the risk, asks the routing engine for a decision, records the attempt in the history, and logs one audit line.

### How the code is split

Each package has one job.

- config: RoutingConfig and ProviderPolicy hold each provider's preferred amount range, its wider fallback range and its supported banks, plus the rule priorities. RiskPolicy holds the risk thresholds. Every policy number lives here and nowhere else.
- rules: BankSupportRule, AmountRoutingRule and FallbackRule each answer one yes or no question for one provider. RoutingRules builds them from the config.
- providers: ProviderA and ProviderB simulate processors. They take their limits from the config, can be switched down, and process anything inside their fallback range.
- routing: DefaultRoutingEngine runs the rules and builds a RouteDecision, which carries the answer of every rule as a RuleResult. DecisionLogger prints the audit line. RoutingService ties risk, routing, history and logging together.
- risk: BasicRiskEvaluator turns the amount and recent activity into a RiskLevel with the reasons for it. TransactionHistory remembers earlier attempts.

### Policy

| Provider | Preferred range (both ends inclusive) | Fallback range (both ends inclusive) | Banks |
|---|---|---|---|
| ProviderA | R0.00 to R5000.00 | R0.00 to R10000.00 | FNB, ABSA, CAPITEC |
| ProviderB | R2000.00 and above | R0.00 and above | FNB, ABSA, NEDBANK, STANDARD BANK |

Provider A is the cheap rail for small payments, and Provider B has no upper limit and more banks. Between R2,000 and R5,000 both prefer the payment. The fallback range is what a provider can still process when it is used as a backup. It always covers the preferred range, and ProviderPolicy refuses a policy where it does not. These numbers are business decisions that live in RoutingConfig.defaults().

### Rule priority timeline

A lower priority number runs first. The priorities are named constants in RoutingConfig, with gaps left so a new kind of rule can slot in. Rules with the same priority keep the order they were given, so the audit trail is the same every time.

1. BankSupport rules run first (priority 10), one per provider.
2. Amount rules run next (priority 20), one per provider.
3. If no provider's bank rule matched, the engine stops. There is no chosen provider, fallbackUsed is false, the reason names the bank, and the fallback rules never run.
4. Otherwise a provider qualifies when it is available and all of its primary rules matched. If one or more qualify, the one listed first in RoutingConfig wins (the tie-break), and fallbackUsed is false.
5. If the bank is supported but no provider qualifies, the Fallback rules run (priority 90). Each one checks the bank and the provider's fallback range. The first available provider whose fallback rule matched is chosen and fallbackUsed is true. That provider processes anything inside its fallback range, so the payment can complete. The reason says why each provider missed out.
6. If no fallback rule matches an available provider (for example the amount is above every fallback range, or the providers that support the bank are down), there is no chosen provider and fallbackUsed stays false, because no fallback was actually used. The reason says why each fallback rule failed.

### Tie-break and the config order

The order of the policies in RoutingConfig is the tie-break order. DefaultRoutingEngine(config, providers) takes its rules and that order from the config and puts the providers into it, whatever order they were passed in. It refuses wiring that does not match the config one to one: a provider with no policy, a policy with no provider, a duplicate, or a null. Changing the order in the config changes the winner, and nothing can make the two disagree silently.

### Risk levels

The level is the higher of two signals, and both read their numbers from RiskPolicy.

- Amount: below R10,000.00 is LOW, R10,000.00 to R49,999.99 is MEDIUM, and R50,000.00 and above is HIGH.
- Velocity: count the earlier attempts from the same bank in the 10 minutes up to the transaction's own timestamp (both ends included). Fewer than 3 is LOW, 3 or 4 is MEDIUM, and 5 or more is HIGH.

Risk is scored before the attempt is recorded, so a payment never counts against itself, and it does not change the route. A R60,000 payment is HIGH risk and is still routed normally. Each level comes with its reasons, one for the amount and one for the velocity.

### Audit line

Every decision is logged as one line. It shows what came in, the risk label and why, which provider was chosen, whether the fallback was used, what each rule answered in the order the rules ran, and the reason. This is scenario 1 from the demo:

```
[RouteDecision] time=2026-12-02T10:00:00Z bank=FNB amount=R100.00 risk=LOW riskWhy="Amount R100.00 is below the MEDIUM threshold of R10000.00; 0 earlier attempts from FNB in the last 10 minutes, below the MEDIUM threshold of 3" provider=ProviderA fallback=false rules=BankSupport[ProviderA]:matched > BankSupport[ProviderB]:matched > Amount[ProviderA]:matched > Amount[ProviderB]:failed reason="ProviderA chosen: it passed BankSupport[ProviderA], Amount[ProviderA] and is available."
```

Someone reviewing a HIGH label can read riskWhy to see whether the amount or the recent attempts caused it, without rebuilding the history. The line is built by DecisionLogger.format, so a test checks it word for word.

### Two decision traces

Trace 1, a tie. Input: R3500.00 from FNB, both providers up, no history. This one is covered by the test tieBetweenProvidersIsWonByTheOneListedFirst.

- Rules checked, in order: BankSupport[ProviderA] matched, BankSupport[ProviderB] matched, Amount[ProviderA] matched (3500.00 is at most 5000.00), Amount[ProviderB] matched (3500.00 is at least 2000.00).
- Decision: both providers qualified, so ProviderA wins because it is listed first in RoutingConfig. fallbackUsed is false and the risk is LOW. The reason reads "ProviderA chosen over ProviderB: all qualified, and ProviderA is listed first in the provider order (tie-break)."

Trace 2, a fallback. Input: R6000.00 from CAPITEC, both providers up, no history. This is scenario 3 of the demo.

- Rules checked, in order: BankSupport[ProviderA] matched, BankSupport[ProviderB] failed (Provider B does not support CAPITEC), Amount[ProviderA] failed (6000.00 is above 5000.00), Amount[ProviderB] matched. Then the fallback rules ran: Fallback[ProviderA] matched (CAPITEC is supported and 6000.00 is inside R0.00 to R10000.00) and Fallback[ProviderB] failed (bank).
- Decision: no provider passed all its primary rules, so the fallback engaged. ProviderA is chosen with fallbackUsed true and a risk of LOW. The reason reads "Fallback used: no primary provider qualified (ProviderA: failed Amount[ProviderA]; ProviderB: failed BankSupport[ProviderB]). ProviderA chosen as fallback: its fallback rule matched (it supports the bank and the amount is inside its fallback range) and it is available."
- Processing: ProviderA accepts the payment when it is processed, because 6000.00 is inside its fallback range. The test fallbackRoutedTransactionCanBeProcessedByTheChosenProvider checks this.

### Demo scenarios

`mvn compile exec:java@routing-demo` runs these four, and RoutingServiceTest asserts the same results.

| Scenario | Input | Expected |
|---|---|---|
| Low amount | R100.00, FNB | ProviderA, fallbackUsed false |
| Unsupported bank | R100.00, TYMEBANK | no provider, fallbackUsed false, reason names TYMEBANK |
| Fallback | R6000.00, CAPITEC | ProviderA, fallbackUsed true |
| Provider down | R100.00, FNB, ProviderA down | ProviderB, fallbackUsed true, reason says ProviderA is unavailable |

A fifth case is covered by a test and not by the demo: R10000.01 from CAPITEC is above every fallback range, so there is no provider, fallbackUsed is false, and the reason says no fallback provider could take it.

### Class diagram: routing

```
RoutingService
   |-- BasicRiskEvaluator ---> RiskPolicy, TransactionHistory, RiskAssessment (level + reasons)
   |-- DefaultRoutingEngine --> built from RoutingConfig + providers (config order = tie-break)
   |-- TransactionHistory
   '-- DecisionLogger ---> prints a RouteDecision (one RuleResult per rule) and the risk reasons

RoutingConfig ---> ProviderPolicy (one per provider: preferred range, fallback range, banks)
RoutingRules.forConfig(config) ---> BankSupportRule, AmountRoutingRule, FallbackRule
                                    (one of each per ProviderPolicy)
ProviderA, ProviderB extend BasePaymentProvider (name and limits come from their ProviderPolicy)
```

### Where Provider C would plug in

Signing Provider C next month means three changes and nothing else. Add a ProviderPolicy for it to RoutingConfig.defaults(), where its position in the list sets its tie-break order. Add a ProviderC class that extends BasePaymentProvider, which is about five lines like ProviderA. Pass it in the provider list when the engine is built. DefaultRoutingEngine puts it into the config's order, RoutingRules.forConfig builds its three rules, and the engine, the logger and the risk code do not change. If the provider list and the config disagree, the engine refuses to start. The tests anotherProviderGetsItsRulesWithoutChangingTheFactory and the ConfigWiringTest tests check this.

### Trade-offs

I kept every number in the config and made each rule speak for one provider, so the engine has no provider-specific logic and no big if/else. The cost is more small objects, and every provider gets the same three kinds of rule. A provider that needs a genuinely different kind of rule would mean writing a new rule class.

The tie-break is the order of the providers in the config, and the engine enforces it. That is simple and always gives the same answer, but it is not cost-aware. A cheapest-provider tie-break would need a fee field in ProviderPolicy. The lower-level engine constructor that takes a list of rules and a list of providers is still there for tests and for callers who build their own rules. It does not check the order against a config, so the config constructor is the one to use.

The fallback has its own range per provider, wider than the preferred range, and both the fallback rule and the provider's own processing use it. That means a fallback route can always complete, and a test checks 240 combinations of amount, bank and provider availability to prove that no route ends on a provider that would decline. An earlier version ignored the amount and could choose a provider that then declined the payment. The cost of the current design is that a fallback provider may be more expensive than the preferred one, and an amount above every fallback range (R10000.01 from CAPITEC, for example) gets no route at all and says so. The R10,000 limit is an example business decision, and it is set in one place.

When no provider can take a payment, whether the bank is unsupported, the amount is out of every fallback range or the providers are down, I report no provider and fallbackUsed false. The alternative was to mark it as a fallback, but no fallback provider was actually used, and the brief says the flag must be honest.

The audit line carries each rule's answer and the reasons behind the risk label, so it is long, but it stays on one line so that it can be searched. RouteDecision still exposes the list of rule names, and the answers sit in a second list in the same order.

The risk history lives in memory, is counted per bank and not per customer, and is lost when the program stops. That is enough to show the idea, but a real system would need a shared store and a customer identifier.