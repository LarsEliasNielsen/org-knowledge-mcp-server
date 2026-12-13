# Clean Architecture

Large Spring projects should apply **Hexagonal Architecture** (Alistair Cockburn, 2005), also known as **Ports & Adapters**, as codified in **Clean Architecture** (Robert C. Martin, 2017).

The central idea is the **Dependency Rule**: source code dependencies must always point *inward*. The domain sits at the center and knows nothing about the outside world. Infrastructure, frameworks, and delivery mechanisms (HTTP, queues, databases) are details: they live on the outside and depend on the domain, never the reverse.

```text
                        ┌─────────────────────────────┐
                        │        Infrastructure       │
                        │  ┌───────────────────────┐  │
                        │  │      Application      │  │
                        │  │  ┌─────────────────┐  │  │
                        │  │  │     Domain      │  │  │
                        │  │  │  (no deps)      │  │  │
                        │  │  └─────────────────┘  │  │
                        │  └───────────────────────┘  │
                        └─────────────────────────────┘

Inbound:   HTTP / Queue  ──►  Controller / Consumer  ──►  Use case  ──►  Domain
Outbound:  Use case      ──►  Port (interface)       ◄──  JPA adapter  ──►  Database
```

The rules that follow from this design are listed in [Clean Architecture Invariants](Clean%20Architecture%20Invariants.md).

## Layers

### Domain

The center of the hexagon. Aggregates, entities, value objects, domain events and the port interfaces for persistence. No framework dependencies: no Spring, no JPA, no Jackson.

### Application

Orchestrates the domain. One use case per class (an *interactor* in Clean Architecture terms), each with a single public method. Depends on the domain only, with one exception: framework annotations that mark the class as a component or set its transaction boundary, such as Spring's `@Service` and `@Transactional`, are allowed. The transaction boundary belongs on the use case, and moving it into configuration classes costs more than it gains.

### Infrastructure

Adapters that implement ports and integrate frameworks: persistence, messaging, external HTTP clients.

### API

The inbound HTTP adapter: controllers and request and response models. Controllers translate HTTP to application commands and back.

## Ports

Ports are **interfaces defined by the domain or application layer** that describe what the outside world must provide. They express a need without caring how it is fulfilled.

### Input ports

The operations the application offers to the outside world, implemented by use cases and called by controllers and consumers.

### Output ports

The operations the application needs from the outside world, such as loading an aggregate or publishing an event.

```kotlin
interface OrderRepository {
    fun findById(id: OrderId): Order?
    fun save(order: Order)
}

interface DomainEventPublisher {
    fun publish(event: DomainEvent)
}
```

## Adapters

Adapters are **infrastructure implementations of ports**. They translate between the domain model and external concerns (SQL, JSON, HTTP, message queues).

```kotlin
@Repository
class JpaOrderRepository(
    private val jpa: OrderJpaRepository,
) : OrderRepository {
    override fun findById(id: OrderId): Order? = jpa.findByIdOrNull(id.value)?.toDomain()
    override fun save(order: Order) { jpa.save(order.toEntity()) }
}
```

The JPA entity and its mapping stay inside the adapter. See [JPA and Kotlin](../kotlin-guidelines/JPA%20and%20Kotlin.md) for the entity rules.

## Example package structure

```text
├── domain/             # Center of the hexagon. Zero framework dependencies.
│   ├── model/          # Aggregates, entities, value objects
│   ├── event/          # Domain events (facts that happened)
│   └── repository/     # Port interfaces (what persistence must provide)
├── application/        # Orchestration layer. Depends on domain only.
│   ├── usecase/        # One class per use case (Clean Architecture interactors)
│   └── port/           # Output port interfaces (e.g. DomainEventPublisher)
├── infrastructure/     # Adapters: implement ports, integrate frameworks.
│   ├── persistence/    # JPA entities, Spring Data repos, repository adapters
│   └── messaging/      # Event publisher adapter (Spring events → SQS/Kafka)
└── api/                # HTTP adapter: controllers, request/response models
```
