# Stateless Services

A stateless service keeps nothing in memory that a later request depends on. Any instance can serve any request, so instances can be added, removed and replaced at will. Our services are stateless by decision; this page explains the reasoning and the patterns that follow.

## Why

Services run as several instances behind a load balancer, and every deploy replaces all of them. State in memory is lost on every deploy and invisible to the other instances:

- A user's second request lands on another instance and finds nothing.
- Sticky sessions pin users to instances, which unbalances load and still loses state on deploy.
- Scaling down kills the instances that hold someone's state.

## Where state goes instead

| State | Store |
| --- | --- |
| Business data | The service's database |
| Sessions, login state | A signed token held by the client, or a shared cache |
| Rate limits, short-lived counters | A shared cache such as Redis |
| Progress of a long-running job | A database table the job updates as it goes |
| Uploaded files | Object storage |

## What is still allowed in memory

- **Caches** whose loss only costs performance: price tables, configuration, reference data. Every instance builds its own, and a cold cache gives the same answers, only slower.
- **Request-scoped data** that lives and dies within one request.
- **Immutable data loaded at startup**, such as a bundled rule set.

The test: if this instance is killed now and the request retried on another, is the result the same? If yes, the state is fine.

## Patterns

### Scheduled jobs

A job scheduled in every instance runs once per instance. Use a distributed lock (ShedLock, or a database row lock) so it runs once in total, and make it safe to restart halfway.

### Idempotent retries

A client that times out retries, possibly on another instance. Store the idempotency key and result in the shared database, not in memory, so any instance can answer the retry.

### Graceful shutdown

On shutdown, stop accepting new requests, finish the ones in progress, then exit. Kubernetes sends `SIGTERM` and waits for the grace period. Spring Boot shuts down gracefully by default; set `spring.lifecycle.timeout-per-shutdown-phase` shorter than the platform's grace period, so in-flight work completes before the process is killed.

## Related

- [Architecture Decision Records](Architecture%20Decision%20Records.md) on how such decisions are recorded.
- [Transactional Outbox](Transactional%20Outbox.md) for events that must survive an instance dying mid-request.
