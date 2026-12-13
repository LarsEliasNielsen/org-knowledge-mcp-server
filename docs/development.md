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
  fixture rule base under `server/src/test/resources/fixtures`.
- Tests never depend on what is in `rules/` and `articles/`: those folders hold the organization's own content, and
  the example content there gets replaced. Tests that need a realistic body of content use the test corpus in
  `server/src/test/resources/corpus`: 41 articles in six collections, a rule base across all three layers, a sample
  project and the search evaluation questions.
- Content gates validate whatever `rules/` and `articles/` hold, so `./gradlew build` and CI keep invalid content from
  reaching deployment. `RuleContentTest` loads the bundled rules through `ValidateRuleBase` and fails listing every
  error; [rules-model.md](rules-model.md) lists the checks. `ArticleContentTest` loads the bundled articles through
  `ValidateArticles`, fails on a hard error and prints every warning to the build output without failing, so a bad
  article never blocks a rule change. `AcronymCoverageTest` prints a warning for every acronym no article or glossary defines. Empty
  folders pass.
- `SearchEvaluationTest` runs the evaluation questions in `corpus/article-questions.yaml` through the search index
  over the corpus. It prints each question as a hit or a miss, with what ranked instead, and fails when fewer than 90% find
  their article (or an alternative) in the top 3; `-PsearchHitRateTarget=0.95` changes the bar. It also fails when the
  index for a generated corpus of 1,000 articles takes 2 seconds or more to build.
- `SampleProjectTest` resolves the corpus sample project's `.rules.yaml` against the corpus rules and fails on any
  warning. For `examples/sample-project` it checks only that the manifest parses and the project docs it names exist,
  since its rule ids stop matching once the example rules are replaced.

## Cataloguing articles

The `catalogue-articles` Claude Code skill (`.claude/skills/catalogue-articles/SKILL.md`) drafts topics, aliases and
glossary entries into a collection's `_collection.yaml` for review in a pull request. It never edits articles. Run it
in a local checkout when articles are added, or when `AcronymCoverageTest` lists acronyms without a definition: it
warns about every acronym used in an article that neither an article nor a curated glossary defines. In the test
corpus such an acronym fails the build.
