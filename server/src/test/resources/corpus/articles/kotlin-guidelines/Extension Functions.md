## Extension Functions

Extension functions add functions to a type without changing it. Used well, they make call sites read like the domain. Used everywhere, they scatter a type's behaviour across files nobody thinks to search.

## Good uses

### Mapping between layers

Mapping functions between a domain type and a DTO or entity belong to the outer layer, so the domain stays unaware of them:

```kotlin
// infrastructure/persistence/InvoiceMapping.kt
fun Invoice.toEntity(): InvoiceEntity = InvoiceEntity(id = id.value, status = status.name /* ... */)
fun InvoiceEntity.toDomain(): Invoice = Invoice.restore(InvoiceId(id), InvoiceStatus.valueOf(status) /* ... */)
```

### Readable test fixtures and assertions

```kotlin
fun Int.apiCalls() = Quantity(toLong())
val usage = 12_000.apiCalls()
```

Keep these in test sources only.

### Extending library types you do not own

A small helper on a JDK or framework type, such as `Instant.toBillingPeriod(zone)`, is fine when it is used in several places.

## Bad uses

### Domain behaviour

Behaviour that enforces an aggregate's invariants belongs inside the aggregate. An extension cannot reach private state, so it tempts you to make that state public.

### Extensions on very general types

`String.isValidIdempotencyKey()` shows up in auto-complete on every string in the codebase. Make a domain primitive instead; see [Value Classes and Domain Primitives](Value%20Classes%20and%20Domain%20Primitives.md).

### Utility dumps

A file called `Extensions.kt` or `Utils.kt` grows without limit. Put each extension next to the code that uses it, in a file named after what it does.

## Things to know

- Extensions are resolved statically, by the declared type, not the runtime type. They do not override and are not polymorphic.
- A member function always wins over an extension with the same signature.
- An extension on a nullable receiver (`fun String?.orBlank()`) can be called on `null`; make that intent obvious from the name.
