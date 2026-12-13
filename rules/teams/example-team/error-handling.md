---
id: example-team-error-handling
title: Example team error handling
kind: guideline
scope: { languages: [kotlin] }
owner: example-team
status: active
summary: How the example team reports failures from external services in Kotlin.
related: [kotlin-error-handling]
last-reviewed: 2026-12-01
---
# Example team error handling

Example rule document in the team layer: it applies to projects whose `.rules.yaml` names `team: example-team`, and
its front matter narrows it to Kotlin projects. A team rule can override a language rule.

## External services

### EXT-ERR-001 Translate client errors at the adapter
```rule
overrides: [KT-ERR-001]
```
Adapters for external services catch every client exception and return a sealed failure type with the service's
error code. Nothing from the client library crosses the adapter boundary.
