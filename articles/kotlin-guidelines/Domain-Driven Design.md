## Domain-Driven Design (DDD)

The domain is the heart of the system. Every technical decision must serve the domain model, and the code uses the same words as the people who know the business.

## Glossary

| Term | Definition |
| --- | --- |
| Aggregate | A cluster of entities and value objects treated as one unit for changes. Outside code only holds a reference to its root. |
| Aggregate root | The one entity in an aggregate that outside code may reference and call. It enforces the aggregate's invariants. |
| Entity | An object defined by its identity, not its attributes. Two entities with the same ID are the same thing. |
| Value object | An immutable object defined only by its attributes, such as `Money` or `BillingPeriod`. Two equal value objects are interchangeable. |
| Domain event | A fact about something that has happened in the domain, named in past tense. |
| Repository | A port that loads and saves whole aggregates, as if they were in an in-memory collection. |
| Bounded context (BC) | A boundary inside which one model and one vocabulary apply consistently. |
| Ubiquitous language (UL) | The shared vocabulary of developers and domain experts, used in conversation and in code. |
| Anti-corruption layer (ACL) | A translation layer that keeps a foreign model from leaking into a bounded context. |

## Building blocks

### Aggregates

- Keep aggregates small. Reference other aggregates by ID, not by object.
- Change one aggregate per transaction. Coordinate changes across aggregates with [domain events](Event-Driven%20Design.md).
- All changes go through methods on the root. No public setters.

#### Example

```kotlin
class Order private constructor(
    val id: OrderId,
    private val lines: MutableList<OrderLine>,
    status: OrderStatus,
) {
    var status: OrderStatus = status
        private set

    fun addLine(line: OrderLine) {
        check(status == OrderStatus.DRAFT) { "Cannot add lines to a ${status.name.lowercase()} order" }
        lines += line
    }
}
```

### Entities and value objects

- Prefer value objects. Model something as an entity only when its identity matters over time.
- Value objects validate themselves on construction, so an invalid instance cannot exist.

### Repositories

One repository per aggregate root, declared in the domain layer and implemented by an adapter. See [Clean Architecture](../architecture/Clean%20Architecture.md) for ports and adapters.

## Strategic design

### Bounded contexts

Each bounded context owns its model. The same word can mean different things in two contexts: a *customer* in billing is an account with a payment method, while a *customer* in support is a person with open tickets. Do not force one shared model on both.

### Ubiquitous language

- Name classes, methods and events after the terms domain experts use.
- When the language changes, rename the code.
- A term that needs a translation between code and conversation is a sign of a modelling gap.
