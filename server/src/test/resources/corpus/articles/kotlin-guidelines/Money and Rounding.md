# Money and Rounding

Money bugs are expensive and hard to see: a rounding error of a fraction of a cent, repeated over a million invoice lines, is real money that someone has to explain to an auditor.

## Never use floating point

`Double` and `Float` cannot represent most decimal fractions exactly. `0.1 + 0.2` is `0.30000000000000004`. Use `BigDecimal`, or a `Long` of minor units (cents) where performance demands it.

```kotlin
data class Money(val amount: BigDecimal, val currency: Currency) {
    operator fun plus(other: Money): Money {
        require(currency == other.currency) { "Cannot add $currency and ${other.currency}" }
        return Money(amount + other.amount, currency)
    }
}
```

Create `BigDecimal` from a string or a `Long`, never from a `Double`: `BigDecimal(0.1)` is `0.1000000000000000055511151231257827...`.

## Currencies

Every amount carries its currency, as an ISO 4217 code (`EUR`, `DKK`, `JPY`). The currency decides the number of decimals, its *minor unit*:

| Currency | Minor unit | Smallest amount |
| --- | --- | --- |
| EUR, DKK, USD | 2 | 0.01 |
| JPY | 0 | 1 |
| BHD, KWD | 3 | 0.001 |

Take the scale from `Currency.getDefaultFractionDigits()`, never hard-code two decimals.

## Rounding

### When to round

Calculate with full precision and round once, at the point where an amount becomes final: an invoice line, a tax amount, a payment. Rounding intermediate results makes totals drift.

### How to round

Use `RoundingMode.HALF_EVEN` (banker's rounding) unless a law or contract says otherwise. It rounds halves to the nearest even digit, so rounding errors cancel out over many amounts instead of always going up.

| Amount | `HALF_UP` | `HALF_EVEN` |
| --- | --- | --- |
| 2.345 | 2.35 | 2.34 |
| 2.355 | 2.36 | 2.36 |

### Comparing amounts

`BigDecimal.equals` compares scale too: `2.0` is not equal to `2.00`. Use `compareTo` in domain logic, or normalise the scale in the `Money` constructor.

## Splitting amounts

Splitting 100.00 into three equal parts gives 33.33 three times, and a cent goes missing. Allocate the remainder explicitly: 33.34, 33.33, 33.33. Proration and discounts across invoice lines need the same care.

```kotlin
fun Money.allocate(parts: Int): List<Money> {
    val scale = currency.defaultFractionDigits
    val base = amount.divide(parts.toBigDecimal(), scale, RoundingMode.DOWN)
    val remainder = amount - base * parts.toBigDecimal()
    val unit = BigDecimal.ONE.movePointLeft(scale)
    val extra = (remainder / unit).toInt()
    return List(parts) { i -> Money(if (i < extra) base + unit else base, currency) }
}
```
