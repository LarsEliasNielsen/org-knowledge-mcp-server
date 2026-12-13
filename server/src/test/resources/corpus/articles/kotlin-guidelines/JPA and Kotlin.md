# JPA & Kotlin

JPA was designed for Java and conflicts directly with Kotlin's defaults of final classes and immutable fields. These rules exist to prevent silent runtime failures.

## Entity classes must be open

Hibernate creates proxy subclasses for lazy loading and transaction management. Final classes cannot be subclassed: Hibernate will either fail at startup or fall back to suboptimal behaviour.

- The Kotlin JPA plugin (`kotlin("plugin.jpa")`) adds no-arg constructors to `@Entity`, `@MappedSuperclass`, and `@Embeddable`, but it does **not** open them.
- The Kotlin Spring plugin (`kotlin("plugin.spring")`) opens Spring-managed classes (`@Component`, `@Transactional`, etc.), but it does **not** open `@Entity`.
- Add an `allOpen` block for the JPA annotations to `build.gradle.kts`:

```kotlin
allOpen {
    annotation("jakarta.persistence.Entity")
    annotation("jakarta.persistence.MappedSuperclass")
    annotation("jakarta.persistence.Embeddable")
}
```

Because `allOpen` handles this at compile time, entity classes do **not** need an explicit `open` keyword in source.

## Never use `data class` for entities

`data class` generates `equals`/`hashCode` using all constructor properties. Managed entities must use identity-based equality (primary key only), or you risk broken `Set`/`Map` membership during the entity lifecycle. Use a regular class.

## Use `var` for entity fields

Hibernate hydrates entities via the no-arg constructor followed by reflective field assignment. `val` fields can be set this way today, but JEP 500 will restrict final field modification through reflection. Use `var` for all entity fields as the safe default.

## Null safety and primary keys

Kotlin's null safety is bypassed when Hibernate sets fields via reflection.

### Primary keys

Two distinct cases:

- **Auto-generated primary keys** (`@GeneratedValue`): must be nullable (`Long?`, `UUID?`). Before the entity is persisted, the key is genuinely undefined; a non-nullable type is a lie.
- **Domain-assigned primary keys** (a UUID assigned by the domain aggregate before `save()`): non-nullable is acceptable because the value is always set before JPA sees the entity. Document this assumption once, in a comment on the entity's `@Id` field or on the repository adapter that maps it.

### Other fields

Technically non-key fields should be nullable too, because Hibernate bypasses Kotlin's type system. In practice, `nullable = false` constraints in the database enforce this at a stronger boundary. Non-nullable fields backed by database constraints are acceptable; understand the trade-off and do not confuse it with genuine null-safety guarantees.

## Field access over property access

Place JPA mapping annotations on fields, not on property getters. Field access is simpler and avoids edge cases with Kotlin's property accessor generation.

```kotlin
@Entity
@Table(name = "orders")
class OrderEntity(
    @Id
    var id: UUID,

    @Column(nullable = false)
    var status: String,
)
```
