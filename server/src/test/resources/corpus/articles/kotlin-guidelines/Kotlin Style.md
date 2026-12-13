# Kotlin Style

Follow the [official Kotlin coding conventions](https://kotlinlang.org/docs/coding-conventions.html). The highlights below add to them.

## Immutability First

- Prefer `val` over `var` everywhere. `var` requires justification.
- Prefer immutable collections (`List`, `Map`, `Set`) over mutable ones. Return mutable collections only when callers must mutate them, which should be rare.
- Domain objects are immutable. Mutations produce new instances.

JPA entities are the exception; see [JPA and Kotlin](JPA%20and%20Kotlin.md).

## Null Safety

- Never use `!!`. It is a runtime assertion that the compiler already asked you to handle properly.
- Represent optional domain concepts with explicit types (`sealed class`, nullable with intent) rather than `Optional<T>`.
- A `null` from a repository means "not found." Return a `Result<T>` or a domain-specific sealed type when the absence has business meaning.

## Naming

- Packages: lowercase, no underscores - `com.example.billing.domain.model`
- Classes and interfaces: `UpperCamelCase` - `UsageEvent`, `PricingStrategy`
- Functions and properties: `lowerCamelCase` - `calculateCost()`, `billingPeriod`
- Constants: `SCREAMING_SNAKE_CASE` - `MAX_RETRY_ATTEMPTS`
- Domain events: noun + past participle - `InvoiceGenerated`, `UsageRecorded`
- Repository methods: `findBy…`, `save`, `delete` - consistent with DDD vocabulary

## Functions

- Prefer expression bodies for simple, single-expression functions.
- Use named arguments when a call site has multiple parameters of the same type or boolean flags.
- Keep functions short. If a function needs a comment to explain its sections, it should be multiple functions.

## Data Classes

- Use `data class` for value objects and domain events.
- Use regular classes for aggregates: equality by identity, not structural equality.

## Sealed Classes / Result Types

Model outcomes explicitly. A function that can fail in domain-meaningful ways should return a sealed type, not throw an exception.

```kotlin
sealed class UsageRecordResult {
    data class Recorded(val event: UsageEvent) : UsageRecordResult()
    data object Duplicate : UsageRecordResult()
    data class Invalid(val reason: String) : UsageRecordResult()
}
```

The caller handles every case, and the compiler checks that none is missed:

```kotlin
when (val result = recordUsage(command)) {
    is UsageRecordResult.Recorded -> created(result.event)
    UsageRecordResult.Duplicate -> ok()
    is UsageRecordResult.Invalid -> badRequest(result.reason)
}
```
