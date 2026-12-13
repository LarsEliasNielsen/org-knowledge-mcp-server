# Architecture

## Modules

The server follows Clean Architecture with one Gradle module per ring. Dependencies point inward only, so the core
logic for rules and articles has no dependency on Ktor, MCP or file formats.

```
server  →  infrastructure  →  application  →  domain
```

| Module | Responsibility | Depends on |
|---|---|---|
| `domain` | Entities and value objects: documents, rules, rule ids, scopes, layers, project contexts and overrides, the `RuleBase` aggregate, and articles with their ids and sections. Pure policy such as scope matching and scope narrowing. | Kotlin stdlib only |
| `application` | Use cases: `GetGuidelines` (the layer resolver), `ListDocs`, `GetDoc` and `ValidateRuleBase` (all checks across documents) and `ValidateArticles` (hard errors, warnings and link checks across articles). Defines the ports `RuleSource`, `RuleRepository`, `ArticleSource` and `ArticleRepository`. | `domain` |
| `infrastructure` | Adapters: the Markdown parser (commonmark-java plus kaml for front matter), the lenient article parser (commonmark-java, no front matter), the `.rules.yaml` manifest parser, filesystem and classpath sources for rules and for articles, and the in-memory repositories the server reads from. | `application` |
| `server` | The Ktor application: configuration, startup loading and validation, `/health`, the MCP endpoint and tool definitions that map use-case results to MCP results. Composition root in `Application.kt`. Bundles `rules/` and `articles/` into the JAR. | all of the above |

A new delivery mechanism, such as a lint CLI for project repos, becomes a module next to `server` and reuses
`application` and `infrastructure`.

Content and server share one repo. The loaders take the rules and articles locations as configuration, so the content can move to
its own repo later without code changes.

## Bounded contexts

The code holds three bounded contexts, defined in the [glossary](glossary.md): rules (rule documents, the rule base and
`get_guidelines`), articles (articles, collections and term definitions) and search (chunks and the index over both).
They share the modules rather than owning one each, and meet only at ids and slugs: articles never produce rules, and
search points back to `get_doc` or `get_article` for full text.

## Request handling

`/mcp` runs the SDK's stateless Streamable HTTP transport (`mcpStatelessStreamableHttp`), which builds a fresh MCP
server for every request. Building one must stay cheap, so the rule base is parsed and validated once at startup
and shared through an `AtomicReference`; there is no hot reload. With no session state, any instance can serve any
request and the server scales horizontally.

The build bundles `rules/` and `articles/` as classpath resources with a generated index file, since classpath
directories can't be listed inside a JAR. The article index also records each file's last commit date, taken from
`git log` at build time; files without a commit get the build date.

Articles load at startup next to the rule base, into their own `ArticleLibrary`: they never produce rules, take
part in layering or change what `get_guidelines` returns.

## Search

Search works on chunks, not whole documents. `Chunker` in `domain` splits every article, and the prose of every
visible rule document, at H1 to H4 headings, with rule blocks left out. A chunk under 200 tokens merges into its
parent section when the result stays under 1,500 tokens, never into a sibling, so its section always holds its text; a chunk over 1,500 tokens splits at paragraph breaks, keeping
code blocks whole. Tokens are approximated as four characters each. Every chunk keeps its heading path and the section
`get_article` or `get_doc` returns for it: any heading for an article, the enclosing H2 for a rule document.

The search-index port (`SearchEngine` builds a `SearchIndex`, which answers a `SearchQuery` with ranked `SearchHit`s)
lives in `application`. `Bm25SearchEngine` in `infrastructure` implements it with a hand-written BM25F, no dependency:
fields weighted title over headings over curated terms over body, English stop words dropped and plurals folded.
`BuildSearchIndex` builds it once at startup, beside the rule base, from every article and the prose of every
visible rule document: one index, one search entry point, while `get_guidelines` stays authoritative for rules.
Lucene remains an option behind the same port; `SearchIndexContract` is the test suite any engine must pass.

`TermExtractor` in `domain` takes the definitions already written in articles: rows of glossary tables (headed
`Term`/`Acronym` and `Definition`/`Meaning`/`Expansion`), bold lead terms (`**SLO**: …`), acronym expansions written
either way round (`Service Level Objective (SLO)`, `SLO (Service Level Objective)`, checked against the initials),
and H2 or H3 headings that name a thing whose first sentence defines it. Code is never read. Each definition keeps
its article and section, and its names feed the terms field of the chunk that holds it, next to the topics and aliases
curated in `_collection.yaml`. The terms field has no length normalisation: a glossary chunk holding fifty terms
matches one of them as strongly as a chunk holding one.
