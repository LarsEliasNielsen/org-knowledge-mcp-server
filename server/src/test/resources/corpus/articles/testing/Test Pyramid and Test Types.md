# Test Pyramid and Test Types

The test pyramid describes the balance of a healthy suite: many fast unit tests at the bottom, fewer integration tests in the middle, and a handful of end-to-end tests at the top. The higher a test sits, the more it proves and the slower and more fragile it is.

```text
           ╱ E2E ╲            few      slow    proves the whole system
          ╱───────╲
         ╱ Integr. ╲          some
        ╱───────────╲
       ╱    Unit     ╲        many     fast    proves one piece of logic
      ╱───────────────╲
```

The principles behind the pyramid are in [Testing Principles](Testing%20Principles.md).

## Test types

### Unit tests

Test one class or function in isolation, with no Spring context, database or network. Domain logic lives here: pricing, invoice state transitions, validation.

- Run in milliseconds. A suite of thousands finishes in seconds.
- Use real collaborators from the domain; fake only ports.

### Integration tests

Test that components work together through real infrastructure: a use case with its repository adapter and a real database, or a controller with the full Spring MVC stack.

#### Persistence tests

Run against a real database in a container; see [Testcontainers Setup](Testcontainers%20Setup.md). Test the mapping, the queries and the constraints, not the domain logic again.

#### Web layer tests

Use `@WebMvcTest` with the use case mocked. Test status codes, validation errors and the JSON shape; leave business rules to the unit tests.

### Contract tests

Test that a service and its consumers agree on the API, without deploying both. See [Contract Testing for APIs](Contract%20Testing%20for%20APIs.md).

### End-to-end tests

Test a user journey through deployed services, such as "record usage, close the period, receive an invoice". Keep them few: one per critical journey. A failing E2E test should be backed by a lower-level test that pins down the cause.

## Choosing the level

Test each behaviour at the lowest level that can prove it. A rounding rule belongs in a unit test; that the rounded amount is stored with the right scale belongs in a persistence test.

## Anti-patterns

- **Ice-cream cone**: most coverage in slow UI or E2E tests, few unit tests. The suite is slow and flaky.
- **Testing the mock**: a test that only verifies that mocks were called in a certain order proves nothing about behaviour.
- **Coverage as a goal**: 100% line coverage with weak assertions catches less than 80% with sharp ones.
