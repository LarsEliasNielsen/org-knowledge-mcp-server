# Architecture Decision Records

An Architecture Decision Record (ADR) captures one significant decision: the situation, what was decided, and what follows from it. A year later, it answers "why on earth is it built like this?" without anyone having to remember.

## When to write one

Write an ADR when a decision:

- is hard to reverse, such as choosing a database or splitting a service;
- constrains how other teams build, such as "services are stateless";
- was contested, so the reasons for the outcome are worth keeping.

Do not write one for choices a single pull request can undo.

## Template

```markdown
# ADR-0007: Publish domain events through a transactional outbox

## Status
Accepted (2026-11-20)

## Context
What forces are at play: requirements, constraints, the problem.

## Decision
What we decided, in one or two paragraphs. Start with "We will ...".

## Consequences
What becomes easier, what becomes harder, and what we now have to do.
```

## Lifecycle

| Status | Meaning |
| --- | --- |
| Proposed | Open for comments in a pull request. |
| Accepted | Merged; the decision applies. |
| Superseded | Replaced by a later ADR, which it links to. |
| Deprecated | No longer applies, and nothing replaces it. |

An accepted ADR is never edited, apart from its status. To change a decision, write a new ADR that supersedes the old one. The history of decisions is part of the record.

## Writing a good ADR

### Context

Describe the forces honestly, including the inconvenient ones: deadlines, team skills, budget. A decision that looks wrong without its context will be reversed for the wrong reasons.

### Options considered

List the alternatives and why each was rejected. "We did not consider X" is a valid and useful statement.

### Consequences

Include the negative ones. Every decision has costs; an ADR that lists none has not been thought through.

## Where they live

ADRs live in the repository they concern, numbered in sequence: `docs/adr/0007-transactional-outbox.md`. Decisions that span services go in a shared architecture repository. Rules that follow from an ADR, such as "keep no session state in service memory", are written into the guidelines the ADR points to.

See [Stateless Services](Stateless%20Services.md) for an example of the reasoning behind an accepted ADR.
