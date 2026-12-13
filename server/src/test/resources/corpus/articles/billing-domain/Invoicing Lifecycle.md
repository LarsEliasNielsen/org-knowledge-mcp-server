# Invoicing Lifecycle

An invoice moves through a fixed set of states. Only the `Invoice` aggregate changes its state, and every transition publishes a domain event.

```text
DRAFT ──finalize──► FINALIZED ──payment succeeded──► PAID
                        │
                        ├──payment failed──► PAST_DUE ──payment succeeded──► PAID
                        │                        │
                        │                        └──dunning exhausted──► UNCOLLECTIBLE
                        │
                        └──credit note covers full amount──► VOID
```

## States

### Draft

Created when a billing period opens. Recalculated whenever aggregated usage changes. A draft has no invoice number and is not visible to the customer.

### Finalized

When the grace period ends, the draft is finalized: it gets a sequential invoice number, VAT is calculated, and a PDF is sent to the customer. A finalized invoice never changes again.

### Paid

The PSP has confirmed a successful payment attempt for the full amount. Partial payments keep the invoice in its current state and reduce the amount due.

### Past due

The first payment attempt failed, or the due date passed without payment. Dunning starts.

### Uncollectible

Dunning ended without payment. The account is suspended and the amount is handed to collections.

### Void

A credit note cancelled the full amount. Used for invoices issued in error.

## Corrections

Never edit a finalized invoice. Issue a credit note for the wrong amount, then, if needed, a new invoice for the right one.

| Situation | Correction |
| --- | --- |
| Customer was overcharged | Credit note for the difference |
| Invoice sent to the wrong customer | Credit note for the full amount (invoice becomes void), new invoice to the right customer |
| Late usage after finalizing | Nothing; it is billed in the current period (see [Usage Ingestion](Usage%20Ingestion.md)) |

## Dunning

Dunning retries payment and reminds the customer on a fixed schedule, counted from the due date:

| Day | Action |
| --- | --- |
| 0 | Payment attempt; reminder email if it fails |
| 3 | Second payment attempt |
| 7 | Third payment attempt and warning that the account will be suspended |
| 14 | Account suspended; invoice marked uncollectible |

How failed payment attempts are classified and retried is described in [Payment Failures and Retries](payments/Payment%20Failures%20and%20Retries.md).

## Events

| Event | Published when |
| --- | --- |
| `InvoiceFinalized` | A draft becomes finalized. |
| `InvoicePaid` | The amount due reaches zero. |
| `InvoicePastDue` | The first payment attempt fails or the due date passes. |
| `InvoiceVoided` | A credit note cancels the full amount. |
| `InvoiceMarkedUncollectible` | Dunning ends without payment. |
