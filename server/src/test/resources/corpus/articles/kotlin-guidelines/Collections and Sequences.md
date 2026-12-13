# Collections and Sequences

Kotlin's collection functions make data transformations short and readable. A few habits keep them correct and fast.

## Read-only by default

`List`, `Set` and `Map` are read-only views; `MutableList` and friends allow changes. Expose the read-only types from every public API, even when the implementation is mutable inside.

```kotlin
class Invoice {
    private val _lines = mutableListOf<InvoiceLine>()
    val lines: List<InvoiceLine> get() = _lines.toList()
}
```

Returning `_lines` directly would let a caller cast it back to `MutableList` and change the aggregate behind its back.

## Lists versus sequences

Collection operations are eager: each step creates a new list. Sequences are lazy: each element goes through all steps before the next one starts.

```kotlin
// Eager: three intermediate lists
events.filter { it.metric == metric }.map { it.quantity }.sum()

// Lazy: no intermediate lists
events.asSequence().filter { it.metric == metric }.map { it.quantity }.sum()
```

### When to use a sequence

- Many elements (tens of thousands or more) and several chained steps.
- A step that can stop early, such as `first` or `take`.
- Input that is itself lazy, such as lines read from a file.

For a handful of elements, lists are as fast and easier to debug. Do not convert by default.

## Useful functions

| Need | Function |
| --- | --- |
| Group into a map of lists | `groupBy { it.customerId }` |
| Index by a unique key | `associateBy { it.id }` |
| Sum a property | `sumOf { it.quantity }` |
| Split into two lists by a condition | `partition { it.isLate }` |
| Process in fixed-size batches | `chunked(500)` |
| Pairs of neighbours | `zipWithNext()` |

`sumOf` with a `BigDecimal` selector sums money correctly; see [Money and Rounding](Money%20and%20Rounding.md).

## Pitfalls

### Nested lambdas

More than two levels of nested `it` make code unreadable. Name the parameters, or extract a function.

### associateBy with duplicate keys

`associateBy` keeps the last element for a duplicate key and drops the rest silently. Use `groupBy` when duplicates are possible, or check first.

### Side effects in map

`map` is for transforming; use `forEach` or a loop for side effects. A `map` whose result is ignored hides what the code does.
