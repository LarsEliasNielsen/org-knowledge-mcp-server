# Test corpus

A realistic body of content for tests that need more than a fixture: 41 articles in six collections, a rule base
across the org, language and team layers, a sample project wired to that rule base, and the search evaluation
questions in `article-questions.yaml`. It was the repo's pilot content.

Tests use this corpus instead of the repo's `rules/` and `articles/`, which hold each organization's own content.
Changing an article here can change search rankings: run `./gradlew build` and check `SearchEvaluationTest`.
