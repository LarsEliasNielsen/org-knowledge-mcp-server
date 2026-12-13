# Payment Failures and Retries

A payment attempt can fail for reasons the customer can fix, reasons that will pass by themselves, and reasons nobody can fix. Retrying the wrong kind wastes attempts, annoys the customer and can raise the PSP's fraud score for our account.

## Failure categories

The PSP adapter maps every PSP decline code to one of four categories. Nothing from the PSP's SDK leaves the adapter (see [Clean Architecture](../../architecture/Clean%20Architecture.md)).

| Category | Examples | Retry? |
| --- | --- | --- |
| Soft decline | Insufficient funds, issuer unavailable | Yes, on the dunning schedule |
| Hard decline | Card stolen, account closed, invalid card number | No; ask the customer for a new payment method |
| Authentication required | SCA needed, 3DS challenge | No automatic retry; send the customer an authentication link |
| Technical error | PSP timeout, network error, HTTP 5xx from the PSP | Yes, immediately, up to 3 times with backoff |

## Retrying technical errors

A timeout does not tell us whether the PSP charged the card. Every payment attempt therefore carries an idempotency key, and a retry reuses the key of the attempt it repeats. The PSP returns the original result instead of charging twice.

### Backoff

Retry after 1, 4 and 16 seconds, with up to 20% jitter. After the third failure, the attempt is recorded as failed with category *technical error* and dunning takes over.

## Soft declines and dunning

Soft declines are retried only on the days in the [dunning schedule](../Invoicing%20Lifecycle.md). Retrying a soft decline several times on the same day rarely succeeds and counts against our account with the card schemes.

## Hard declines

After a hard decline, the payment method is marked unusable and no further attempts are made with it. The customer gets an email asking for a new payment method; the invoice stays past due.

## Chargebacks

A chargeback is not a payment failure: the payment succeeded and was later reversed. It is handled by finance, not by retries. The invoice goes back to *past due*, and the chargeback appears as a negative line in the next settlement batch (see [Settlement and Payouts](Settlement%20and%20Payouts.md)).
