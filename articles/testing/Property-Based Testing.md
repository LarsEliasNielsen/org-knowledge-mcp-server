# Property-Based Testing

An example-based test checks one input against one expected output. A property-based test states a rule that must hold for *every* input, and lets the framework generate hundreds of inputs to try to break it. When it finds a failing input, it shrinks it to the smallest one that still fails.

It finds the edge cases nobody thought to write down: zero, negative numbers, empty lists, boundary values between tiers.

## Finding properties

Good properties for domain code:

| Kind | Example |
| --- | --- |
| Invariant | A rated amount is never negative. |
| Round trip | `parse(format(amount)) == amount` |
| Equivalence | Tiered pricing of N units equals the sum of pricing each tier's share separately. |
| Monotonicity | More usage never costs less under tiered pricing. |
| Idempotence | Recording the same usage event twice gives the same aggregated usage as recording it once. |

Monotonicity is a good example of a property that holds for one model and not another: under volume pricing, more usage *can* cost less. See [Pricing Models](../billing-domain/Pricing%20Models.md).

## Example

With Kotest's property testing:

```kotlin
class TieredPricingProperties : StringSpec({
    val strategy = TieredPricingStrategy()

    "more usage never costs less" {
        checkAll(Arb.long(0L..1_000_000L), Arb.long(0L..1_000L)) { quantity, extra ->
            val base = strategy.calculate(usageOf(quantity), standardTiers)
            val more = strategy.calculate(usageOf(quantity + extra), standardTiers)
            more shouldBeGreaterThanOrEqual base
        }
    }
})
```

## Guidelines

- Keep property tests next to the example tests for the same class. Properties complement examples; they do not replace them.
- Turn every shrunk failure into an example-based regression test.
- Fix the seed in CI when a property fails, so the failure can be reproduced; the framework prints it.
- Keep generators close to the domain: generate valid `Money` and `UsageEvent` values, not arbitrary strings that are rejected at once.
