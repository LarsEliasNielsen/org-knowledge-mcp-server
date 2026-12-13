# Contract Testing for APIs

A contract test checks that a provider and its consumers agree on an API, without running them together. It replaces most of the end-to-end tests that would otherwise be needed to catch a breaking change.

## Consumer-driven contracts

In consumer-driven contract (CDC) testing, each consumer writes down the requests it sends and the responses it relies on. The provider runs those contracts in its own build and fails if it breaks one.

1. The consumer's tests run against a stub generated from the contract.
2. The contract is published to a shared broker.
3. The provider's build fetches every consumer's contract and replays it against the real provider.
4. Before deploying, either side checks the broker: is this version compatible with what is in production?

A consumer only asserts on fields it uses. The provider can then add fields freely and knows exactly which consumers a removal would break.

## What a contract covers

- Request method, path, headers and body shape.
- Response status, headers and the fields the consumer reads.
- Provider states, such as "customer 42 exists with an open billing period".

A contract does not cover business rules. "An invoice total is the sum of its lines" belongs in the provider's unit tests.

## Provider states

The provider sets up each state before replaying the interaction. Keep states named after the domain, not the database:

```kotlin
@State("customer has an open billing period")
fun customerWithOpenPeriod() {
    customers.save(aCustomer(id = CustomerId(FIXED_ID)))
    billingPeriods.open(CustomerId(FIXED_ID), YearMonth.of(2026, 12))
}
```

## Schema checks versus contracts

Comparing the OpenAPI document of two versions catches removed endpoints and fields. It does not show which consumer uses what, so it cannot tell a harmless removal from a breaking one. Use both: the schema diff as a quick check in the provider's build, contracts for the consumers you know. See [OpenAPI Documentation](../kotlin-guidelines/OpenAPI%20Documentation.md).

## When not to use contract tests

- For a public API with unknown consumers: publish a versioned OpenAPI document and a deprecation policy instead.
- For two modules in the same deployable: a normal integration test is simpler.
