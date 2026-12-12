# Event-Driven Design

Events are facts. They record something that *has happened*, expressed in past tense.

## Domain Events

- Name events in past tense.
- Events are **immutable data**.
- Every event carries: the aggregate ID it originated from, a timestamp, and the relevant state change.
- Consumers must be **idempotent**. Processing the same event twice must produce the same result.

```kotlin
data class UsageRecorded(
    val eventId: UUID = UUID.randomUUID(),
    val customerId: CustomerId,
    val metric: UsageMetric,
    val quantity: Long,
    val idempotencyKey: IdempotencyKey,
    val occurredAt: Instant,
)
```

## Event Publishing

- The **application layer** publishes events after a successful domain operation, not the domain itself.
- Use an abstraction so the domain and application layers are not coupled to Spring's `ApplicationEventPublisher` or any queue technology.

```kotlin
interface DomainEventPublisher {
    fun publish(event: DomainEvent)
}
```

### Publishing after commit

Publish only once the transaction that changed the aggregate has committed. Otherwise a consumer can react to a change that was rolled back. With Spring, `@TransactionalEventListener(phase = AFTER_COMMIT)` covers in-process listeners; for a message broker, use a transactional outbox.

## Event Consumers

- A consumer handles one event type and does one thing. No fan-out logic inside a single handler.
- Consumers belong to the **application layer**. Infrastructure concerns (deserialization, acknowledgement) belong to the infrastructure adapter.

### Idempotency

Use the event's `eventId` or `idempotencyKey` to detect a redelivered event. Store the keys of processed events in the same transaction as the change they caused.
