# Glossary of Engineering Acronyms

Acronyms used in design documents, incident reviews and code reviews. Domain terms for billing are in the [Billing Glossary](../billing-domain/Billing%20Glossary.md).

## Delivery

| Acronym | Expansion | Meaning |
| --- | --- | --- |
| CI | Continuous Integration | Every change is merged often and verified by an automated build and test run. |
| CD | Continuous Delivery / Continuous Deployment | Every verified change can be released (delivery) or is released automatically (deployment). |
| PR | Pull Request | A proposed change, reviewed before it is merged. |
| SemVer | Semantic Versioning | `MAJOR.MINOR.PATCH`: major for breaking changes, minor for new features, patch for fixes. |
| ADR | Architecture Decision Record | A short document recording one architecture decision, its context and its consequences. |
| DoD | Definition of Done | The checklist a change must meet before it counts as finished. |

## Reliability

| Acronym | Expansion | Meaning |
| --- | --- | --- |
| SLI | Service Level Indicator | A measured value of service behaviour, such as the share of requests answered within 300 ms. |
| SLO | Service Level Objective | The target for an SLI, such as 99.9% of requests within 300 ms over 30 days. |
| SLA | Service Level Agreement | A contractual promise to customers, with consequences if it is broken. Looser than the SLO. |
| MTTR | Mean Time To Recovery | The average time from the start of an incident to full service. |
| MTBF | Mean Time Between Failures | The average time between incidents. |
| RPO | Recovery Point Objective | The maximum data loss accepted after a failure, measured in time. |
| RTO | Recovery Time Objective | The maximum time accepted to restore service after a failure. |

### Error budget

The error budget is the room an SLO leaves for failure: with an SLO of 99.9%, 0.1% of requests may fail. While budget remains, the team ships features; once it is spent, reliability work comes first.

## Delivery performance

The four DORA metrics, from the DevOps Research and Assessment program, measure how well a team delivers:

- **Deployment frequency**: how often the team releases to production.
- **Lead time for changes**: time from commit to running in production.
- **Change failure rate**: share of releases that cause an incident or rollback.
- **Time to restore service**: equivalent to MTTR.

## Architecture and integration

| Acronym | Expansion | Meaning |
| --- | --- | --- |
| DDD | Domain-Driven Design | Designing software around a model of the business domain. See [Domain-Driven Design](../kotlin-guidelines/Domain-Driven%20Design.md). |
| CQRS | Command Query Responsibility Segregation | Separate models for changing state and for reading it. |
| DLQ | Dead-Letter Queue | Where messages go after a consumer has failed to process them a set number of times. |
| ACL | Anti-Corruption Layer | A translation layer that keeps a foreign model out of a bounded context. Not to be confused with access control list. |
| API | Application Programming Interface | The contract a component offers to its callers. |
| REST | Representational State Transfer | An architectural style for HTTP APIs built on resources and standard methods. |
| JPA | Jakarta Persistence API | The Java standard for object-relational mapping; Hibernate implements it. |
| ORM | Object-Relational Mapping | Mapping between objects in code and rows in a relational database. |

## Security

| Acronym | Expansion | Meaning |
| --- | --- | --- |
| PII | Personally Identifiable Information | Data that identifies a person, such as a name, email address or IP address. |
| PCI DSS | Payment Card Industry Data Security Standard | The security standard for systems that store, process or transmit card data. |
| PAN | Primary Account Number | The card number. Never logged, never stored outside the PSP. |
| OIDC | OpenID Connect | An identity layer on top of OAuth 2.0 for signing users in. |
| mTLS | Mutual TLS | TLS where both client and server present certificates. |
| RBAC | Role-Based Access Control | Permissions granted to roles, and roles to users. |
