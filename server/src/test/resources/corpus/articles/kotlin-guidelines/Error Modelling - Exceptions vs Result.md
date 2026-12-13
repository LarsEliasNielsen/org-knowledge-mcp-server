# Error Modelling: Exceptions vs Result

Kotlin has no checked exceptions, so nothing forces a caller to handle a failure. The choice between throwing and returning decides whether the compiler helps.

## Two kinds of failure

| | Expected failure | Unexpected failure |
| --- | --- | --- |
| Examples | Duplicate usage event, card declined, invoice already finalized | Database down, null where none can be, bug |
| Caller can act on it | Yes | No, beyond logging and failing |
| Model as | A sealed result type | An exception |

## Expected failures: sealed types

A sealed type lists every outcome, and `when` makes the caller handle each one. Adding an outcome later breaks every call site that does not handle it, which is what you want.

```kotlin
sealed interface FinalizeResult {
    data class Finalized(val invoice: Invoice) : FinalizeResult
    data object AlreadyFinalized : FinalizeResult
    data class GracePeriodOpen(val endsAt: Instant) : FinalizeResult
}
```

See also the sealed-class example in [Kotlin Style](Kotlin%20Style.md).

### Why not kotlin.Result

`Result<T>` carries any `Throwable` as its failure. The caller cannot see which failures to expect, and `runCatching` also catches `CancellationException`, which breaks coroutines (see [Coroutines in Practice](Coroutines%20in%20Practice.md)). Use it at most inside infrastructure code, never as a domain return type.

### Why not Arrow's Either

`Either<Error, T>` works well, but it adds a library and a functional style to every layer. A sealed type per use case is plain Kotlin and reads well enough. Choose one style per codebase and stick to it.

## Unexpected failures: exceptions

- Let them propagate to one place that handles them: the controller advice, the message consumer's error handler.
- Log an exception once, where it is handled, not at every layer it passes through.
- Use `require` for invalid arguments and `check` for invalid state. Both throw with a message, and both document the assumption.

## Mapping to HTTP

| Outcome | Status |
| --- | --- |
| Success | 200 or 201 |
| Validation failed | 400 |
| Expected domain failure, such as already finalized | 409 or 422, with a problem description |
| Not found | 404 |
| Unexpected exception | 500, with no internal details in the body |

Use the Problem Details format (RFC 9457, `application/problem+json`) for error bodies.

### Problem Details with kotlinx-serialization

Spring's built-in `ProblemDetail` is serialized with Jackson. A project that uses kotlinx-serialization instead needs its own type with the standard fields:

```kotlin
@Serializable
data class Problem(
    val type: String = "about:blank",
    val title: String,
    val status: Int,
    val detail: String? = null,
    val instance: String? = null,
)
```

Return it with the content type `application/problem+json`, and annotate it with `@Schema` like any other response class; see [OpenAPI Documentation](OpenAPI%20Documentation.md).
