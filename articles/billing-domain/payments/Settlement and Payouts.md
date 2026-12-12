## Settlement and Payouts

When the PSP captures a payment, the money does not reach our bank account at once. The PSP collects captured payments into settlement batches and pays each batch out as one bank transfer.

## Settlement batches

A settlement batch holds every payment captured in one settlement day, minus refunds and chargebacks from the same day, minus the PSP's fees.

### Settlement day

A settlement day runs from one cut-off time to the next. Payments captured after the [cut-off time](Cut-off%20times.md) belong to the next settlement day.

### Batch contents

Each batch arrives as a settlement report with one line per item:

| Line type | Effect on the payout |
| --- | --- |
| `CAPTURE` | Adds the payment amount |
| `REFUND` | Subtracts the refunded amount |
| `CHARGEBACK` | Subtracts the disputed amount and a chargeback fee |
| `FEE` | Subtracts the PSP's processing fee |

## Payouts

The PSP pays out each settlement batch two business days after the settlement day (T+2). A batch whose total is negative is not paid out; the PSP deducts the difference from the next batch.

## Reconciliation

Reconciliation matches every line in the settlement report to a payment attempt and its invoice, and the payout total to the bank statement.

### Daily run

The reconciliation job runs when the settlement report arrives, usually around 06:00 UTC.

#### Matched lines

The payment attempt is marked settled and the invoice payment is booked in the ledger.

#### Unmatched lines

The line is put on the reconciliation exception list. Finance reviews the list every business day. Common causes:

- A payment captured directly in the PSP dashboard, outside our system.
- A refund issued by support in the PSP dashboard.
- A chargeback for a payment older than our retention window.

### Payout does not match the report

If the bank transfer differs from the report total, stop and escalate to finance. Do not adjust ledger entries to make the numbers match.
