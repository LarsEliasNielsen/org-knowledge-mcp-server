# Flaky Tests

A flaky test passes and fails on the same code. Each flaky test teaches the team to ignore red builds, which is how real failures get merged. Treat a flaky test as a bug with priority over new work.

## Handling a flaky test

1. Reproduce it: run the test repeatedly (JUnit's `@RepeatedTest`, or Kotest's `invocations`) until it fails, with the seed and logs kept.
2. If it cannot be fixed today, quarantine it: tag it so the main build skips it, and open a ticket with an owner.
3. Fix the cause. Never "fix" a flaky test by adding a retry or a longer sleep.
4. Remove it from quarantine. A quarantined test with no owner after two weeks is deleted.

## Common causes

### Time

Tests that call `Instant.now()` fail at midnight, at month end, or when the CI agent is slow.

- Inject a `Clock` and use a fixed one in tests.
- Billing code is especially exposed: a test that creates usage "now" can land in a different billing period than expected on the last day of the month.

### Ordering and shared state

- Tests that depend on running in a certain order, or on data another test left behind.
- Static mutable state, singletons, caches that survive between tests.
- Fix: each test sets up the data it needs; see the isolation strategies in [Testcontainers Setup](Testcontainers%20Setup.md).

### Concurrency and asynchrony

#### Waiting with sleep

`Thread.sleep(500)` is too long on a fast machine and too short on a loaded one. Poll for the expected state with a timeout instead (Awaitility, or Kotest's `eventually`).

#### Unawaited coroutines

A test that launches a coroutine and does not wait for it asserts before the work is done. Use `runTest` and structured concurrency.

### Collections without order

Asserting on the order of a `Set`, a `HashMap`, or a query without `ORDER BY` passes until the hash or the query plan changes. Assert on contents, or sort first.

### Environment

Time zones, locales (decimal comma versus decimal point), and file path separators differ between laptops and CI. Set them explicitly in the test setup.

## Measuring flakiness

Track test results across builds. A test that failed and then passed on rerun of the same commit is flaky by definition; report those weekly.
