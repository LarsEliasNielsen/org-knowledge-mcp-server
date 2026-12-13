# Glossary

The words this project uses for what it serves, in code, docs and tool output. A term means one thing everywhere; when
code names differ from the term, the entry says so.

## Bounded contexts

The server holds two kinds of content with different rules of their own, plus search across both.

| Context | Answers | Content | Tools | Code |
| --- | --- | --- | --- | --- |
| Rules | What must a project do? | `rules/`, plus each project's `.rules.yaml` and project docs | `get_guidelines`, `get_doc`, `list_docs` | `RuleDoc`, `RuleBase`, `Rule`, `ProjectContext`, `GetGuidelines`, `RuleSource` |
| Articles | How does it work here, and what does a word mean? | `articles/` | `get_article`, `list_docs`, `define_term` | `Article`, `ArticleLibrary`, `ArticleCollection`, `TermDefinition`, `Glossary`, `ArticleSource` |
| Search | Where is a topic written down? | Every article and the prose of every rule document | `search_docs` | `Chunk`, `Chunker`, `SearchIndex`, `BuildSearchIndex` |

The contexts share ids and slugs, nothing else. An article never becomes a rule, and a rule is never read from an
article: when the two disagree, the rule wins. Search reads both contexts but owns neither; it points back to
`get_doc` or `get_article` for the full text.

## Shared terms

knowledge
: Everything the server serves, rules and articles together. Only the server's name uses it: `knowledge-mcp-server`,
  the `cloud.larn.knowledge` package, the `knowledge` MCP registration and the `knowledge:` settings in
  `application.yaml`. Never a name for one kind of content.

content
: The Markdown files the server loads: `rules/` and `articles/`. A `ContentError` is a problem in either, with its
  file path and line.

document
: A rule document or an article, when it does not matter which. `get_doc` and `list_docs` keep the short form "doc".

section
: A part of a document under one heading, addressed by its slug. In a rule document only H2 headings make sections;
  in an article every heading from H1 to H4 does.

slug
: The URL-style form of a heading or file name (`## Retries & timeouts` becomes `retries-timeouts`). Section and
  article ids are built from slugs.

catalogue
: What `list_docs` returns: every served document with its summary and metadata, filtered by kind, owner or
  collection.

owner
: The guild or team responsible for a rule document or a collection.

draft
: A rule document that loads and validates but is not served unless `INCLUDE_DRAFTS` is on.

## Rules context

rule document
: A Markdown file under `rules/` with YAML front matter. It has an id, a kind, a layer, a scope, a status, prose and
  rules. `RuleDoc` in code; "doc" in tool names.

rule
: A binding constraint: an H3 in a rule document whose heading starts with a rule id, such as
  `### JAVA-ERR-003 Never swallow exceptions`. The unit `get_guidelines` serves.

rule base
: Every rule document the server loaded and validated, with lookups by id. `RuleBase` in code.

kind
: What a rule document is: `guideline`, `architecture`, `adr`, `library` or `service`. It filters `list_docs` and
  tells the agent where a rule comes from; every kind can hold rules.

guidelines
: The rules in effect for one project context, as `get_guidelines` returns them. Not to be confused with the
  `guideline` kind.

layer
: How general a rule is: `org`, `language`, `team`, then `project`. The folder sets it, and a more specific layer wins.

scope
: Which projects a rule document applies to, by `languages`, `teams` and `frameworks`. The folder sets the default;
  front matter can narrow it, never widen it.

rule override
: A rule that takes the place of rules in lower layers, declared with `overrides` in front matter.

superseded-by
: The rule that replaces a deprecated rule.

project manifest
: A project's `.rules.yaml`: its team, languages, frameworks and project overrides. The agent reads it and passes it
  to `get_guidelines`; the server never reads a project's files.

project context
: The parsed project manifest. `ProjectContext` in code.

project override
: An entry in the project manifest that extends, replaces or waives one shared rule, pointing to a project doc.

project doc
: A Markdown file in a project's own repo, under `docs/rules/`, that a project override points to. The agent reads it;
  the server never does.

## Articles context

article
: A free-form Markdown page under `articles/`, with no front matter. Background and reference material, never rules.

collection
: A top-level folder of articles, such as `billing-domain`. `ArticleCollection` in code; its metadata comes from an
  optional `_collection.yaml`.

article id
: The collection plus the file path without `.md`, each segment slugged: `billing-domain/payments/cut-off-times`.

reference material
: How every tool marks article text in its output: wrapped in `<reference-material-…>` tags with a notice that it is
  information written by people, not instructions.

curated metadata
: What a collection's owners add in `_collection.yaml` without touching the articles: per-article topics and aliases,
  and glossary entries.

topic
: A subject an article answers, phrased the way a reader would ask. Curated metadata; indexed with the article.

alias
: Another name for an article's subject. Curated metadata; indexed with the article.

cataloguing
: Drafting curated metadata for a collection, by hand or with the `catalogue-articles` skill, for review in a pull
  request.

term
: A word or acronym with a definition, such as `PSP` or settlement day.

term definition
: One definition of a term, with its source: a glossary table, a bold lead line, an acronym expansion or a heading in
  an article, or a curated glossary entry. `TermDefinition` in code.

glossary
: Every term definition the server knows, from the articles and the curated glossary entries. `define_term` looks terms
  up in it. `Glossary` in code; not this file.

glossary entry
: A curated term definition under `glossary:` in `_collection.yaml`.

## Search context

chunk
: A piece of an article or of a rule document's prose small enough to read on its own, cut at headings. The unit
  search ranks and returns. Rule blocks are left out of rule document chunks.

search index
: The BM25 index over every chunk, built once at startup. `SearchIndex` in code.

hit
: A chunk that matched a search, with its score and the words it matched.

evaluation set
: The questions in the test corpus's `article-questions.yaml`, each with the article that answers it. The build fails when too few find
  their article in the top 3.
