# Coroutines in Practice

Coroutines make asynchronous code read like sequential code. The price is a set of rules about scopes, dispatchers and cancellation that the compiler does not enforce. This page explains the reasoning; the binding rules are in the coroutines guideline.

## Structured concurrency

Every coroutine runs inside a scope, and a scope does not complete until all its children have. If one child fails, the scope cancels the others and rethrows the failure. Nothing leaks, nothing runs on after the caller has given up.

```kotlin
suspend fun loadInvoiceView(id: InvoiceId): InvoiceView = coroutineScope {
    val invoice = async { invoices.findById(id) }
    val payments = async { paymentAttempts.findByInvoice(id) }
    InvoiceView(invoice.await(), payments.await())
}
```

`GlobalScope` breaks this: a coroutine launched there belongs to nobody and is never cancelled.

### coroutineScope versus supervisorScope

| Scope | When a child fails |
| --- | --- |
| `coroutineScope` | All siblings are cancelled and the failure is rethrown. Use when the results only make sense together. |
| `supervisorScope` | Siblings keep running; handle each child's failure yourself. Use for independent work, such as sending several notifications. |

## Dispatchers

A dispatcher decides which threads a coroutine runs on.

- `Dispatchers.Default`: CPU-bound work, one thread per core.
- `Dispatchers.IO`: blocking I/O, a larger pool.
- `Dispatchers.IO.limitedParallelism(n)`: a view of the IO pool capped at `n` threads, such as one per database connection.

Reference the dispatcher directly where the blocking call is made. Injecting dispatchers through constructors adds a parameter to every class for little gain: `runTest` controls virtual time either way.

```kotlin
class InvoicePdfRenderer {
    suspend fun render(invoice: Invoice): ByteArray = withContext(Dispatchers.IO) {
        blockingPdfLibrary.render(invoice.toTemplateModel())
    }
}
```

## Cancellation

Cancellation is cooperative: a coroutine is cancelled at its next suspension point, by a `CancellationException`.

### Do not swallow CancellationException

`catch (e: Exception)` also catches cancellation and keeps the coroutine running after its caller has gone. Rethrow it:

```kotlin
try {
    psp.capture(payment)
} catch (e: CancellationException) {
    throw e
} catch (e: Exception) {
    log.warn("Capture failed for payment {}", payment.id, e)
}
```

`runCatching` has the same problem: it catches `CancellationException` too. Avoid it in suspending code.

### Timeouts

`withTimeout` cancels the block and throws `TimeoutCancellationException`. `withTimeoutOrNull` returns `null` instead, which is usually easier to handle at a call site.

## Testing

Use `runTest` from `kotlinx-coroutines-test`. It skips `delay` calls in virtual time, so a test of a retry with a 16-second backoff finishes in milliseconds.
