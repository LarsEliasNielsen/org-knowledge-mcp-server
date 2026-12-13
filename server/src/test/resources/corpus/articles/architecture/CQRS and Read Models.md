# CQRS and Read Models

Command Query Responsibility Segregation (CQRS) uses separate models for changing state and for reading it. The write side is the domain model with its aggregates and invariants. The read side is shaped for the screens and reports that query it.

## The problem it solves

An aggregate is designed to protect invariants, not to answer questions. "Show all past-due invoices with the customer's name, the last payment attempt and its decline category" touches three aggregates in two bounded contexts. Loading all of them to build one list is slow, and adding query methods to aggregates bends them out of shape.

## How it works

1. Commands go to the write model: a use case loads an aggregate, changes it and saves it.
2. The change publishes a domain event, such as `InvoicePastDue`.
3. A projection listens for events and updates a read model: a table or document shaped exactly like the query.
4. Queries read the read model directly, without the domain layer.

```text
Command ──► Use case ──► Aggregate ──► Event ──► Projection ──► Read model ◄── Query
```

## Read models

- Denormalised: one row per item in the list, with everything the screen needs.
- Disposable: a read model can be deleted and rebuilt by replaying events or reading from the write side.
- Owned by the module that queries it, not by the module that publishes the events.

### Example: dunning overview

| Column | Source event |
| --- | --- |
| `invoice_id`, `customer_id`, `amount_due` | `InvoicePastDue` |
| `customer_name` | `CustomerRenamed`, `CustomerCreated` |
| `last_attempt_at`, `decline_category` | `PaymentAttemptFailed` |
| removed | `InvoicePaid`, `InvoiceVoided` |

## Eventual consistency

A read model lags behind the write model by the time it takes to process an event, usually milliseconds, sometimes seconds. Design for it:

- After a command, return the result from the write side, not from the read model.
- Show "updated a moment ago" where staleness matters.
- Never make a decision on the write side based on a read model.

## When not to use it

CQRS adds moving parts. For a screen that shows one aggregate, query the repository. Use a read model when a query spans aggregates or contexts, or when its load would hurt the write side.

Projections depend on events being delivered reliably; see [Transactional Outbox](Transactional%20Outbox.md).
