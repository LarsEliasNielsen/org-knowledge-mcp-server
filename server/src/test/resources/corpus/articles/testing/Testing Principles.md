# Testing Principles

These principles apply in any language. The balance between test types is described in [Test Pyramid and Test Types](Test%20Pyramid%20and%20Test%20Types.md).

- **Test behavior, not implementation.** Tests verify that the system does the right thing, not how it does it.
- **Unit test the domain.** Domain logic has no dependencies, so its tests need no framework, no mocks and no application context. They should be fast and numerous.
- **Test use cases with fake ports.** Verify that a use case coordinates domain, repository and event publishing, with in-memory fakes or mocks standing in for the ports. The real adapters are covered by their own integration tests.
- **Do not mock the database in persistence tests.** Run them against the same database engine as production, in a container; see [Testcontainers Setup](Testcontainers%20Setup.md). A mock or an in-memory substitute that diverges from the real database hides the bugs these tests exist to catch.
- **Use builders for test fixtures.** Keep test data construction out of test assertions, so a constructor change touches one builder instead of every test. See [Extensibility & Design Patterns](../kotlin-guidelines/Extensibility%20%26%20Design%20Patterns.md) for a Kotlin example.
- **Name tests as sentences.** A failing test's name should say what broke without opening the file.

```kotlin
@Test
fun `should reject duplicate usage event when idempotency key already exists`() { /* ... */ }
```

```python
def test_rejects_duplicate_usage_event_when_idempotency_key_already_exists(): ...
```

## Small projects

A script or a small tool still deserves tests for its pure functions: parsing, formatting, calculations. They are cheap to write and catch most regressions. Skip the integration and end-to-end layers until the project has something to integrate with.
