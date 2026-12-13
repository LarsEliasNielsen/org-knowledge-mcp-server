# Clean Architecture Invariants

Rules that hold in every service built on [Clean Architecture](Clean%20Architecture.md). A change that breaks one of them needs an explicit, recorded decision.

1. **The domain layer has no framework dependencies.** No Spring, no JPA, no Jackson annotations inside `domain/`.
2. **Never use primitives for domain identifiers.** Wrap every ID and key in a value class.
3. **Never represent money as `Double` or `Float`.** Use `BigDecimal` with an explicit currency, or a money type.
4. **Aggregates enforce their own invariants.** No service is allowed to put an aggregate into an invalid state that the aggregate itself would reject.
5. **Events are immutable and past tense.** No mutable event fields. No imperative event names.
6. **One use case per class.** Application services are thin orchestrators with a single public method.
7. **No business logic in controllers.** Controllers translate HTTP to application commands and back. Nothing more.
8. **Never use `data class` for JPA entities.** Use a regular class. See [JPA and Kotlin](../kotlin-guidelines/JPA%20and%20Kotlin.md).

## Example: value class identifiers

```kotlin
@JvmInline
value class CustomerId(val value: UUID)

@JvmInline
value class OrderId(val value: UUID)

// Does not compile: the types keep the two IDs apart.
fun cancel(orderId: OrderId) { /* ... */ }
cancel(CustomerId(UUID.randomUUID()))
```
