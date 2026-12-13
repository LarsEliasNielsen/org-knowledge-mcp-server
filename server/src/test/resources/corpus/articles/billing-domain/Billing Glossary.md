# Billing Glossary

The shared vocabulary of the billing domain. Use these terms in code, events and conversation; see [Domain-Driven Design](../kotlin-guidelines/Domain-Driven%20Design.md) on ubiquitous language.

## Usage and rating

| Term | Definition |
| --- | --- |
| Usage event | A single record that a customer consumed something billable, such as one API call or one GB of storage. Immutable once accepted. |
| Metric | The kind of thing measured by a usage event, such as `API_CALL` or `STORAGE_GB_HOUR`. |
| Idempotency key | A client-supplied key that identifies a usage event, so a retried submission is recorded once. |
| Aggregated usage | The sum of usage events per customer, metric and billing period. |
| Rating | Turning aggregated usage into money by applying the customer's pricing plan. |
| Late usage | A usage event that arrives after its billing period has closed. |

## Pricing

| Term | Definition |
| --- | --- |
| Pricing plan | The set of prices a customer pays, one price model per metric. |
| Price model | How quantity becomes an amount: flat rate, tiered or volume. See [Pricing Models](Pricing%20Models.md). |
| Tier | A quantity range with its own unit price inside a tiered or volume price model. |
| Commitment | A minimum amount the customer has agreed to pay per billing period, regardless of usage. |
| Proration | Charging part of a period's fixed fee when a plan starts, ends or changes mid-period. |

## Invoicing

| Term | Definition |
| --- | --- |
| Billing period | The time span one invoice covers, a calendar month by default. |
| Grace period | The time after a billing period closes during which late usage is still included. 72 hours by default. |
| Draft invoice | An invoice that is still being calculated and can change. |
| Finalized invoice | An invoice with a number that can no longer change. Corrections are made with a credit note. |
| Credit note | A document that reduces or cancels the amount of a finalized invoice. |
| Dunning | The process of reminding customers about unpaid invoices and retrying payment. |

## Payments and settlement

| Term | Definition |
| --- | --- |
| Payment service provider (PSP) | The external company that charges cards and bank accounts on our behalf. |
| Payment attempt | One try at collecting an invoice amount through the PSP. |
| Chargeback | A payment reversed by the customer's bank after a dispute. |
| Refund | Money returned to a customer at our initiative. |
| Settlement batch | The group of captured payments the PSP pays out together for one settlement day. |
| Cut-off time | The time of day after which a payment falls into the next settlement batch. |
| Payout | The bank transfer from the PSP that settles one settlement batch. |
| Reconciliation | Matching each payout line to the payment and invoice it belongs to. |

## Acronyms

- **ARR**: Annual Recurring Revenue, MRR × 12.
- **MRR**: Monthly Recurring Revenue, the predictable revenue from commitments and fixed fees per month.
- **SCA**: Strong Customer Authentication, the EU requirement to verify card payments with two factors.
- **3DS**: 3-D Secure, the card scheme protocol that performs SCA.
- **VAT**: Value Added Tax, calculated per invoice line from the customer's country.
- **DSO**: Days Sales Outstanding, the average number of days between finalizing an invoice and getting paid.
