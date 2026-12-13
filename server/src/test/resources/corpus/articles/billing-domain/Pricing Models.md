# Pricing Models

A pricing plan assigns one price model to each metric. Rating applies the price model to the aggregated usage of a billing period and produces one invoice line per metric. Each model is a `PricingStrategy`, as described in [Extensibility & Design Patterns](../kotlin-guidelines/Extensibility%20%26%20Design%20Patterns.md).

All amounts are calculated in the plan's currency with `BigDecimal` and rounded once, per invoice line, with `HALF_EVEN` to the currency's minor unit. See [Money and Rounding](../kotlin-guidelines/Money%20and%20Rounding.md).

## Flat rate

Every unit costs the same.

> 12,000 API calls at 0.002 per call = 24.00

## Tiered

Each tier's unit price applies only to the units inside that tier, like income tax brackets.

| Tier | Units | Unit price |
| --- | --- | --- |
| 1 | 1 to 10,000 | 0.003 |
| 2 | 10,001 to 100,000 | 0.002 |
| 3 | above 100,000 | 0.001 |

> 12,000 API calls = 10,000 × 0.003 + 2,000 × 0.002 = 34.00

## Volume

The tier that the *total* quantity falls into sets the unit price for all units. Same table as above:

> 12,000 API calls fall in tier 2, so 12,000 × 0.002 = 24.00

Volume pricing has a cliff: one more unit can lower the total. Sales uses it on purpose to reward growth; support gets questions about it every month.

## Commitments

A commitment is a minimum amount per billing period.

- If rated usage is below the commitment, the invoice gets a *commitment shortfall* line for the difference.
- If rated usage is above it, there is no extra line.
- Commitments are prorated in the first and last billing period of a contract.

## Plan changes

### Upgrade mid-period

The new plan applies from the moment of the change. Usage before and after the change is rated separately, and fixed fees are prorated by day.

### Downgrade mid-period

Downgrades take effect at the start of the next billing period. This avoids crediting fixed fees that were already invoiced in advance.

### Changes to price tables

A price change never applies retroactively. Plans are versioned, and rating uses the version that was active when the usage occurred.
