# Transactional Outbox

The transactional outbox makes "save the change and publish the event" atomic, without a distributed transaction between the database and the message broker.

## The dual-write problem

A use case that saves an aggregate and then publishes an event to a broker writes to two systems:

- Save succeeds, publish fails: the change happened, but nobody hears about it. The invoice is finalized, and no PDF is ever sent.
- Publish succeeds, save rolls back: consumers react to a change that never happened.

Reordering the two steps only swaps which failure you get.

## How the outbox works

1. In the same database transaction as the aggregate change, insert the event into an `outbox` table.
2. A relay process reads unpublished rows from the outbox, publishes them to the broker, and marks them published.
3. Consumers receive the event from the broker as usual.

```sql
CREATE TABLE outbox (
    id            UUID PRIMARY KEY,
    aggregate_id  UUID        NOT NULL,
    event_type    TEXT        NOT NULL,
    payload       JSONB       NOT NULL,
    occurred_at   TIMESTAMPTZ NOT NULL,
    published_at  TIMESTAMPTZ
);
```

Either both the change and the outbox row are committed, or neither is.

## Relay options

### Polling

The relay queries `WHERE published_at IS NULL ORDER BY occurred_at` every second or so. Simple, and good enough for most volumes. Use `FOR UPDATE SKIP LOCKED` when several instances run the relay.

### Change data capture

A change data capture (CDC) tool such as Debezium reads the database's transaction log and publishes new outbox rows. Lower latency and no polling load, but one more piece of infrastructure to run.

## Consequences

### At-least-once delivery

If the relay crashes after publishing but before marking the row, the event is published again. Consumers must be idempotent; see [Event-Driven Design](../kotlin-guidelines/Event-Driven%20Design.md).

### Ordering

Events for one aggregate keep their order if the relay publishes in `occurred_at` order and the broker partitions by `aggregate_id`. There is no global order across aggregates.

### Housekeeping

Delete published rows after a retention period, such as 7 days, or the table grows without limit.

## Within one process

When the publisher and all consumers are in the same deployable, Spring's `@TransactionalEventListener(phase = AFTER_COMMIT)` avoids the rollback case. It does not survive a crash between commit and listener, so use the outbox for anything that must not be lost, such as events that lead to money moving.
