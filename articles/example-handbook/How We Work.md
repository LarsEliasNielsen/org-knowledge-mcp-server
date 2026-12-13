# How we work

An example article: how a change goes from an idea to production. Articles are free-form Markdown written for
people. The first heading becomes the title and this first paragraph becomes the summary shown in search results.

## Shipping a change

Every change starts on a branch and reaches the main branch through a pull request. CI builds and tests the pull
request, a teammate reviews it, and the author merges it once both are green. The binding review rules live in the
rule base; see the [glossary](Glossary.md) for the terms used here.

## Releasing

Merged changes deploy to staging automatically. Production releases happen on weekdays before 15:00, so someone is
around to watch the dashboards afterwards.

## Asking for help

Post in the team channel before spending more than an hour stuck. A short question with what you tried is easier to
answer than a long one without.
