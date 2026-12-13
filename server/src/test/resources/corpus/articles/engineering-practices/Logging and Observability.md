# Logging and Observability

Observability is being able to answer "what is the system doing, and why?" from the outside, without deploying new code. It rests on three signals: logs, metrics and traces. The principles apply in any language; the examples use Kotlin with SLF4J.

## Logs

### Structured logging

Log as JSON in every deployed environment, so fields can be searched and filtered. Put values in fields, not in the message text:

```kotlin
log.atInfo()
    .setMessage("Invoice finalized")
    .addKeyValue("invoiceId", invoice.id.value)
    .addKeyValue("customerId", invoice.customerId.value)
    .log()
```

### Log levels

| Level | Use for |
| --- | --- |
| `ERROR` | A failure that needs a person to act. Every `ERROR` should be worth waking someone for, or it is the wrong level. |
| `WARN` | Something unexpected that the system handled, such as a retried PSP call. |
| `INFO` | Business events: invoice finalized, payout reconciled. A few per request at most. |
| `DEBUG` | Detail for diagnosing a problem. Off in production by default. |

### What never to log

Secrets, tokens, card numbers and personal data beyond IDs, at any level. Debug logs end up in production sooner or later. Precise locations, IP addresses and free-text user input count as personal data. See [Secrets Handling](Secrets%20Handling.md).

## Correlation IDs

When one business operation spans several services or messages, give every incoming request and message a correlation ID, pass it on to every downstream call, and write it to every log line. It connects all the logs of the operation across services.

A single service with no downstream calls gains little from it; the request's own log lines already belong together.

### On the JVM

Put the correlation ID in the Mapped Diagnostic Context (MDC), so the logging framework adds it to every line automatically. MDC is thread-local: in coroutines, carry it with `MDCContext()` from `kotlinx-coroutines-slf4j`, or it is lost when the coroutine switches threads.

## Metrics

Metrics answer "how much and how often" cheaply, for alerting and dashboards.

- Name metrics after what they measure, with the unit: `billing.invoices.finalized`, `psp.capture.duration.seconds`.
- Use tags for dimensions with few values (`outcome=success|soft_decline|hard_decline`). Never use customer IDs or other unbounded values as tags.
- For every external call, record a duration histogram and a count by outcome.

### Service level indicators

The metrics behind each SLO come first: request latency, error rate, and for billing, the age of the oldest unprocessed usage event. See SLI and SLO in the [Glossary of Engineering Acronyms](Glossary%20of%20Engineering%20Acronyms.md).

## Traces

A distributed trace follows one request across services, as a tree of spans with timings. Use OpenTelemetry auto-instrumentation for HTTP, database and messaging calls, and add spans by hand only around significant domain steps, such as rating a billing period.

The trace ID can serve as the correlation ID, so logs and traces join up.
