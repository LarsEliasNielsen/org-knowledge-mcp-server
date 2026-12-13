# Extensibility & Design Patterns

Good architecture makes the right things easy and the wrong things hard.

## Composition Over Inheritance

- Prefer composing behavior through interfaces and delegation over extending base classes.
- Use Kotlin's `by` delegation operator where it removes boilerplate without hiding intent.
- Abstract classes are acceptable for sharing infrastructure concerns (e.g., a base repository). They are not acceptable for sharing domain behavior.

## Strategy Pattern - Pricing Models

Use Strategy where the business adds variants over time, such as pricing models. Adding a new variant must never require modifying existing code (Open/Closed Principle).

```kotlin
interface PricingStrategy {
    fun calculate(usage: AggregatedUsage, config: PricingConfig): Money
}

class TieredPricingStrategy : PricingStrategy { /* ... */ }
class VolumePricingStrategy : PricingStrategy { /* ... */ }
class FlatRatePricingStrategy : PricingStrategy { /* ... */ }
```

## Factory Pattern - Aggregate Construction

Use factory methods or companion object factories for aggregates with complex construction logic. This keeps constructors simple and invalid states impossible.

```kotlin
class Invoice private constructor(/* ... */) {
    companion object {
        fun generate(period: BillingPeriod, usage: AggregatedUsage, pricing: Money): Invoice { /* ... */ }
    }
}
```

Aggregates are regular classes, not `data class`: a data class exposes `copy()`, which bypasses the private constructor and the factory's checks.

## Repository Pattern - Persistence Abstraction

Every aggregate has a repository interface in the domain layer. The domain calls `save(aggregate)` and `findById(id)`, never SQL, never JPA directly. See [Clean Architecture](../architecture/Clean%20Architecture.md) for ports and adapters.

## Builder / DSL Pattern - Test Data

Use builders or Kotlin DSLs for constructing test fixtures. Never construct domain objects inline across many tests: changes to constructors will cascade.

```kotlin
fun aUsageEvent(
    customerId: CustomerId = CustomerId(UUID.randomUUID()),
    metric: UsageMetric = UsageMetric.API_CALL,
    quantity: Long = 1L,
) = UsageEvent(customerId = customerId, metric = metric, quantity = quantity, /* ... */)
```

## Observer / Event Pattern - Decoupled Reactions

Side effects (sending notifications, updating read models) must not live inside the primary business transaction. Publish a domain event; let a separate handler react. See [Event-Driven Design](Event-Driven%20Design.md).
