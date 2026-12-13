# Testcontainers Setup

Testcontainers starts real dependencies (PostgreSQL, Kafka, LocalStack) in Docker for the duration of a test run. Persistence tests run against the same database engine as production, so they catch what an in-memory database or a mock would hide.

## Dependencies

```kotlin
dependencies {
    testImplementation("org.springframework.boot:spring-boot-testcontainers")
    testImplementation("org.testcontainers:testcontainers-junit-jupiter")
    testImplementation("org.testcontainers:testcontainers-postgresql")
}
```

Pin the versions through the Testcontainers BOM in the version catalog, not per module.

## A shared PostgreSQL container

Starting a container takes seconds, so start one per test run, not one per test class.

```kotlin
import org.testcontainers.postgresql.PostgreSQLContainer

object Postgres {
    val container = PostgreSQLContainer("postgres:16-alpine").apply { start() }
}
```

With Spring Boot, register it as a service connection in a test configuration, and Spring points the data source at the container:

```kotlin
@TestConfiguration(proxyBeanMethods = false)
class PostgresTestConfiguration {
    @Bean
    @ServiceConnection
    fun postgres(): PostgreSQLContainer = Postgres.container
}
```

### Image versions

Use the same major version as production, with an explicit tag. Never use `latest`: a new release would change the test environment without a commit.

## Keeping tests independent

A shared container means shared data. Pick one strategy per test suite:

| Strategy | How | Trade-off |
| --- | --- | --- |
| Transaction rollback | `@Transactional` on the test class | Fast, but hides bugs that only appear on commit |
| Truncate before each test | Truncate all tables in a `@BeforeEach` | Reliable; a little slower |
| Unique data per test | Random IDs for every aggregate | Fastest; tests must not count rows |

## Running in CI

CI agents need Docker. Where the agent cannot run Docker, use a remote Docker host or Testcontainers Cloud; do not fall back to an in-memory database.

### Common failures

#### Could not find a valid Docker environment

Docker is not running, or the test process cannot reach the socket. Start Docker Desktop locally; in CI, check that the job has Docker enabled.

#### Tests pass locally, time out in CI

Image pulls are slow on a cold agent. Cache images on the agents or pull them in an earlier step.
