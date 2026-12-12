# Development

## Build

- Kotlin on a JDK 21 toolchain, set once in the `knowledge.kotlin-jvm` convention plugin under `build-logic/`. Every
  module applies it. Compiler warnings fail the build.
- Gradle Kotlin DSL through the wrapper, with all versions in `gradle/libs.versions.toml`.
- `./gradlew :server:buildFatJar` packages the server with the Ktor Gradle plugin. There is no Docker image.
- The build stamps the git SHA as the content version, which `server_info`, `/health` and the MCP
  `Implementation.version` report. A working tree with local changes adds a `-dirty` suffix.
- Maven group and base package: `cloud.larn.knowledge`.

## Libraries

- Ktor 3 through the Ktor BOM. The Netty engine is declared explicitly, since the MCP SDK does not pull one in.
- The official MCP Kotlin SDK (`io.modelcontextprotocol:kotlin-sdk-server`, plus `kotlin-sdk-client` for tests). It is
  pre-1.0 and its API moves between releases, so check its changelog and samples when upgrading.
- commonmark-java for Markdown. Front matter is split off and decoded with kaml and kotlinx.serialization in strict
  mode, so unknown keys fail. The Kotlin data classes are the schema.

## Tests

- JUnit 5 with kotlin.test and Kotest assertions (no Kotest runner).
- Unit tests weigh most on `domain` (scope matching, resolver, precedence) and `infrastructure` (parsing, validation).
- Integration tests run Ktor's `testApplication` with `kotlin-sdk-client` against the real `/mcp` endpoint and a
  fixture knowledge base under `server/src/test/resources`.
- A test loads the real `knowledge/` folder through `ValidateKnowledgeBase` and fails listing every error, so
  `./gradlew build` and CI keep an invalid knowledge base from reaching deployment.
  [knowledge-model.md](knowledge-model.md) lists the checks.
- A test loads the bundled `articles/` through `ValidateArticles`. It fails on a hard error and prints every warning
  to the build output without failing, so a bad article never blocks a rule change.
- `SearchEvaluationTest` runs the evaluation questions in
  `infrastructure/src/test/resources/evaluation/article-questions.yaml` through the search index over the shipped
  content. It prints each question as a hit or a miss, with what ranked instead, and fails when fewer than 90% find
  their article (or an alternative) in the top 3; `-PsearchHitRateTarget=0.95` changes the bar. It also fails when the
  index for a generated corpus of 1,000 articles takes 2 seconds or more to build.
- A test resolves the `.knowledge.yaml` of `examples/sample-project` against `knowledge/` and fails on any warning, so
  the sample stays in sync with the content.

## Cataloguing articles

The `catalogue-articles` Claude Code skill (`.claude/skills/catalogue-articles/SKILL.md`) drafts topics, aliases and
glossary entries into a collection's `_collection.yaml` for review in a pull request. It never edits articles. Run it
in a local checkout when articles are added, or when `AcronymCoverageTest` lists acronyms without a definition: the
test fails on any acronym used in an article that neither an article nor a curated glossary defines.
