---
id: org-code-review
title: Code review
kind: guideline
owner: engineering-leads
status: active
summary: How we open and review pull requests across all repositories.
last-reviewed: 2026-12-01
---
# Code review

Example rule document in the org layer: it applies to every project. Replace it with your own.

## Opening pull requests

### ORG-REV-001 Keep pull requests small
Aim for changes a reviewer can understand in fifteen minutes. Split refactorings from behaviour changes.

### ORG-REV-002 Describe the why
The description states the problem, the chosen approach and how the change was tested.

## Reviewing

### ORG-REV-003 Separate blocking from optional comments
Prefix optional suggestions with `nit:` so the author knows what must change before merging.
