# Value Classes and Domain Primitives

A domain primitive is a small type that wraps one value and guarantees it is valid: a `CustomerId` instead of a `UUID`, a `Quantity` instead of a `Long`. It turns mix-ups into compile errors and validation into something that happens once, at construction.

## Value classes

Kotlin's `value class` wraps a single value without the cost of an extra object in most cases: at runtime it is the underlying value.

```kotlin
@JvmInline
value class CustomerId(val value: UUID)

@JvmInline
value class Quantity(val value: Long) {
    init {
        require(value > 0) { "Quantity must be positive, was $value" }
    }
}
```

`@JvmInline` is required on the JVM.

### When the value is boxed

A value class is boxed into a real object when it is used as a generic type argument, as a nullable type, or through an interface. `List<CustomerId>` holds boxed instances. This rarely matters, but it is why identity checks (`===`) on value classes are not allowed.

## Validation at the boundary

Construct domain primitives where data enters the system: in the controller's request mapping, in the message consumer, in the repository adapter. From there on, the type is the proof that the value is valid.

```kotlin
fun CreateUsageEventRequest.toCommand() = RecordUsage(
    customerId = CustomerId(UUID.fromString(customerId)),
    quantity = Quantity(quantity),
    idempotencyKey = IdempotencyKey(idempotencyKey),
)
```

## Which values deserve a type

- Every identifier. See invariant 2 in [Clean Architecture Invariants](../architecture/Clean%20Architecture%20Invariants.md).
- Values with rules: a quantity that must be positive, an idempotency key with a maximum length.
- Values with a unit: money, durations, data sizes. See [Money and Rounding](Money%20and%20Rounding.md).

Leave plain `String` for free text with no rules, such as a description.

## Serialization and persistence

### kotlinx-serialization

Value classes serialize as their underlying value when annotated with `@Serializable`, so `CustomerId` appears in JSON as a plain string.

### JPA

JPA entities live in the infrastructure layer and use the underlying types. Map between the domain primitive and the column in the repository adapter, not with JPA converters on domain types. See [JPA and Kotlin](JPA%20and%20Kotlin.md).
