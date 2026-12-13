# Org Knowledge MCP Server

An [MCP](https://modelcontextprotocol.io) server that gives coding agents (Claude Code, IDE assistants) the
organization's shared engineering knowledge: guidelines per programming language, software architecture, decisions
(ADRs) and team conventions. The content is plain Markdown in this repo, validated by the build and baked into the
server, so every agent works from the same current rules.

The repo holds three things:

- `rules/`: rule documents, Markdown with YAML front matter, owned by guilds and teams. Their rules are binding.
- `articles/`: free-form Markdown pages grouped in collections, served as reference material and searchable.
- The server: a Kotlin + Ktor application exposing that content as read-only MCP tools.

Both content folders ship with a small example to replace with your own.
[docs/glossary.md](docs/glossary.md) defines the terms used throughout: rule, article, collection, knowledge and more.

## Quick start

You need JDK 21 (the Gradle toolchain finds an installed one) and Git, which stamps the build with the content
version. No Gradle installation is needed; use the wrapper.

1. Clone the repo and run `./gradlew build` once to check the setup. It compiles, runs every test and validates the
   content in `rules/` and `articles/`.
2. Start the server with `./gradlew :server:run` and check it with `curl http://localhost:8080/health`.
3. Connect Claude Code (see [Connect Claude Code](#connect-claude-code)) and ask it something the example content
   covers, such as "Which rules apply to error handling in this project?" from inside `examples/sample-project`.
4. Replace the example content with your own (see [Add your content](#add-your-content)).

## How it works

Rules are organized in layers. A more specific layer wins over a general one:

```
org  →  language  →  team  →  project
```

The folder a document lives in sets its layer (`org/`, `languages/kotlin/`, `teams/example-team/`). A team rule can
override a language rule, and a deprecated rule points to its successor.

The project layer lives in each project's own repo, not here. A project describes itself in a `.rules.yaml`
(team, languages, frameworks) and can extend, replace or waive shared rules with its own docs.

Articles are background, not rules: how things work and what a word means. Agents search them and read them on
demand, and the server labels article text as reference material so it never overrides a rule.

See [rules/README.md](rules/README.md) and [articles/README.md](articles/README.md) for the authoring formats and
[docs/rules-model.md](docs/rules-model.md) for how rules are resolved.

## Add your content

The example content shows the formats. Delete it and add your own:

| Delete | Then add |
|---|---|
| `rules/org/`, `rules/languages/kotlin/`, `rules/teams/example-team/` | Rule documents under `rules/org/`, `rules/languages/<language>/` and `rules/teams/<team>/`, as described in [rules/README.md](rules/README.md). |
| `articles/example-handbook/` | One folder per collection under `articles/`, holding Markdown pages and an optional `_collection.yaml`, as described in [articles/README.md](articles/README.md). |

Keep the two READMEs: they are never served. Either folder can be empty. If you keep using
`examples/sample-project` to try things out, update its `.rules.yaml` to name your own team, languages and rule ids.

To preview changes against a running server without rebuilding, point it at the folders:

```sh
RULES_DIR=../rules ARTICLES_DIR=../articles INCLUDE_DRAFTS=true ./gradlew :server:run
```

The paths are relative to `server/`, the working directory of `:server:run`. Restart the server to pick up edits;
there is no hot reload.

Run `./gradlew build` before opening a pull request. It fails on an invalid rule document or a hard article error,
listing every problem with file and line, and prints article warnings without failing. Run it in CI too, so invalid
content never reaches deployment.

## MCP tools

All tools are read-only.

| Tool | Purpose |
|---|---|
| `get_guidelines` | The rules in effect for a project context, in layer order, with override markers and warnings about overrides that don't apply. |
| `list_docs` | The catalogue of documents and articles with summaries, optionally filtered by kind (`article` for articles only), owner and article collection. |
| `get_doc` | One document's Markdown, or one H2 section of it. |
| `get_article` | One documentation article from `articles/`, or one section of it at any heading level, with its outline, collection, last-changed date and source path. Wrapped in a delimiter that labels it as reference material. |
| `search_docs` | Articles and rule-document prose ranked for a topic, as sections with a highlighted snippet, optionally limited to one collection. Each hit says whether it is an article (background) or a rule document, and how to read it in full. |
| `define_term` | Every definition of a term or acronym from the articles and curated glossaries, each with its source. Tolerant of case and plurals; acronyms match their expansion both ways. An unknown term is an empty result. |
| `server_info` | Server name, content version (git SHA), rule base size, article count, search chunk count and the article warnings found at load. |

Each tool returns Markdown for the model plus structured JSON for clients. The server runs over stateless Streamable
HTTP at `/mcp`. `GET /health` serves health checks.

## Repository layout

```
rules/            Rule documents (Markdown with front matter): your rules go here
articles/         Articles (free-form Markdown) grouped in collections: your articles go here
examples/         A sample project repo wired to the server, to copy into your own projects
domain/           Gradle module: rules model and policy
application/      Gradle module: use cases and ports
infrastructure/   Gradle module: parsing and loading adapters
server/           Gradle module: Ktor app and MCP tools
build-logic/      Shared Gradle convention plugins
docs/             Glossary, architecture, rules model and operating guides
```

The modules follow Clean Architecture with dependencies pointing inward only. Tests never take their expectations
from `rules/` or `articles/`; they use a test corpus under `server/src/test/resources/corpus`. See
[docs/architecture.md](docs/architecture.md) and [docs/development.md](docs/development.md).

## Build and run

`./gradlew build` compiles every module, runs all unit and integration tests and validates the content.

The server bundles `rules/` and `articles/` into its JAR at build time, so a deployed server serves the content of the
commit it was built from. Build the fat JAR and run it:

```sh
./gradlew :server:buildFatJar
java -jar server/build/libs/knowledge-mcp-server.jar
```

Or run it straight from Gradle with `./gradlew :server:run`. The server listens on `http://localhost:8080`. Check it
with `curl http://localhost:8080/health`, which also returns the content version. To call the tools by hand with curl
or an editor's HTTP client, see [docs/calling-the-server.md](docs/calling-the-server.md).

To deploy, run the JAR on a host inside your network and set `ALLOWED_HOSTS` to the hostname clients use (see
[Configuration](#configuration) and [Security](#security)). Rebuild and redeploy to publish content changes.

## Connect Claude Code

Register the server with Claude Code, in the project repo where you want to use it:

```sh
claude mcp add --transport http --scope project knowledge http://localhost:8080/mcp
```

`--scope project` writes a `.mcp.json` that the team can commit. Use `--scope user` to make the server available in
every project instead. For a deployed server, replace `localhost:8080` with its address. Then wire the project up:

1. Add a `.rules.yaml` at the repo root with the project's team, languages, frameworks and overrides.
2. Put project docs that extend or replace shared rules under `docs/rules/`.
3. Add to `CLAUDE.md` (or `AGENTS.md`): read `.rules.yaml`, call `get_guidelines` with it, and give project docs
   precedence over shared rules.

The server also sends this call flow to clients as MCP instructions on connect. Other MCP clients connect the same
way: the endpoint is Streamable HTTP at `/mcp`.

[examples/sample-project](examples/sample-project) has all of this ready and matches the example rules. To try it,
start the server, run `claude` inside `examples/sample-project`, approve the `knowledge` server, and ask for something
the guidelines cover, for example "Which rules apply to error handling in this project?".

## Configuration

Port, allowed hosts and the rules and articles sources are set by environment variables; see
[docs/configuration.md](docs/configuration.md).

## Security

The server has no authentication: run it on localhost or inside an internal network only. In Claude Code's `/mcp`
menu, use Reconnect, not Authenticate. See [docs/security.md](docs/security.md) for the details and for what to add
before exposing it further.

## Further reading

- [rules/README.md](rules/README.md): writing rule documents.
- [articles/README.md](articles/README.md): writing articles and collection metadata.
- [docs/architecture.md](docs/architecture.md): modules and request handling.
- [docs/development.md](docs/development.md): build setup, libraries and tests.
- [docs/rules-model.md](docs/rules-model.md): layers, scope, overrides, visibility and the project layer.
- [docs/configuration.md](docs/configuration.md): settings and environment variables.
- [docs/calling-the-server.md](docs/calling-the-server.md): calling the MCP tools with curl or an HTTP client.
- [docs/security.md](docs/security.md): the security model and what to add before exposing the server.
