# Usage Ingestion

Usage ingestion accepts usage events from product services and stores them for rating. It is the entry point for everything the customer is billed for, so it favours correctness over throughput: an event is either recorded exactly once or rejected with a reason.

## Flow

1. A product service sends a usage event to `POST /usage-events`.
2. The controller validates the request and calls the `RecordUsage` use case.
3. The use case checks the idempotency key, stores the event and publishes `UsageRecorded`.
4. The aggregation consumer adds the event to the customer's aggregated usage for the open billing period.

The event classes and the publishing rules are described in [Event-Driven Design](../kotlin-guidelines/Event-Driven%20Design.md).

## Validation

### Required fields

| Field | Rule |
| --- | --- |
| `customerId` | Must belong to an active customer. |
| `metric` | Must be a metric in the customer's pricing plan. |
| `quantity` | Positive whole number. Zero and negative quantities are rejected; corrections go through a credit note. |
| `occurredAt` | Not more than 5 minutes in the future. |
| `idempotencyKey` | 1 to 128 printable ASCII characters, unique per customer. |

### Responses

- `201 Created`: the event was recorded.
- `200 OK`: an event with the same idempotency key already exists; the original event is returned.
- `400 Bad Request`: validation failed; the body names the field.
- `409 Conflict`: the idempotency key exists with a different payload.

## Idempotency

A product service retries on timeouts, so the same event can arrive more than once. The idempotency key makes a retry safe.

### Same key, same payload

The second request is a duplicate. Nothing is stored and the original event is returned with `200 OK`.

### Same key, different payload

The client has reused a key for a different event, which is a bug on their side. The request is rejected with `409 Conflict` and nothing changes.

## Late usage

An event whose `occurredAt` falls in a closed billing period is late usage.

### Within the grace period

The event is added to the closed period. The draft invoice is recalculated before it is finalized.

### After the grace period

The invoice is already finalized, so the event is added to the current billing period instead and flagged `late=true`. The invoice line shows the original date.

## Troubleshooting

#### A customer says usage is missing

Search the event store by `customerId` and time range. If the events are there but not in aggregated usage, check the aggregation consumer's dead-letter queue (DLQ).

#### A customer is billed twice for the same usage

Check whether the product service sent the events with different idempotency keys. Ingestion cannot detect duplicates that arrive with different keys.
