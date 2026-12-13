# Modular Monolith and Module Boundaries

A modular monolith is one deployable built from modules with strict boundaries. It keeps the simple operations of a monolith while preserving the option to split modules out into services later.

## Why start here

Splitting into services early fixes the boundaries before the domain is understood, and every wrong boundary becomes a network call, a distributed transaction and a deployment dependency. Inside a monolith, moving a boundary is a refactoring.

Split a module out only when there is a concrete reason:

- it needs to scale very differently from the rest;
- a separate team needs to release it independently;
- it has a different availability or security requirement, such as the payment module under PCI DSS.

## Modules

Each module covers one bounded context, such as usage, pricing, invoicing or payments. See [Domain-Driven Design](../kotlin-guidelines/Domain-Driven%20Design.md).

### Inside a module

Each module has its own layers, as described in [Clean Architecture](Clean%20Architecture.md): domain, application and infrastructure.

### Between modules

- A module exposes a small public API: application services and the events it publishes. Everything else is internal.
- Modules never share database tables. Each owns its schema; another module reads its data through its API or keeps its own copy built from events.
- Prefer events over direct calls for anything that does not need an immediate answer. Invoicing listens for `UsageRecorded`; usage does not call invoicing.

## Enforcing boundaries

Boundaries that are not enforced erode within months.

### Build modules

Give each module its own Gradle subproject, with `api` and `implementation` dependencies declared explicitly. The compiler then refuses calls into another module's internals. See [Gradle Build Conventions](../kotlin-guidelines/Gradle%20Build%20Conventions.md).

### Architecture tests

Where modules share a Gradle project, write tests that fail on forbidden dependencies, with ArchUnit or Konsist:

```kotlin
@Test
fun `invoicing does not depend on payments internals`() {
    Konsist.scopeFromPackage("com.example.billing.invoicing..")
        .files
        .assertFalse { it.hasImport { import -> import.name.startsWith("com.example.billing.payments.internal") } }
}
```

### Kotlin internal

`internal` restricts visibility to one Gradle module. Mark everything that is not part of the module's public API as `internal`.

## Splitting a module out

1. Make sure all communication with the module goes through its public API and events.
2. Give it its own database schema, if it does not already have one.
3. Replace in-process calls with HTTP or messaging behind the same interfaces.
4. Deploy it separately.

The better the boundaries, the shorter this list in practice.
