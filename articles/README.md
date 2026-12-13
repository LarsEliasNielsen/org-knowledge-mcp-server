# Articles

Free-form documentation served by the knowledge MCP server as reference material: how things work and how people
work. Articles never become rules; rules live in `rules/`. This README is not served. The
[glossary](../docs/glossary.md) defines the terms used here.

## Example content

`example-handbook/` is an example collection: two articles, a glossary table and a `_collection.yaml` with curated
metadata. Delete it when you add your own collections. Pages exported from a wiki or another tool work as they are.

## Layout

Each top-level folder is a collection. Sub-folders inside a collection are fine and only group pages.

```text
articles/
├── billing-domain/              # collection "billing-domain"
│   ├── _collection.yaml         # optional collection metadata
│   ├── Billing Glossary.md
│   └── payments/
│       └── Cut-off times.md     # id "billing-domain/payments/cut-off-times"
└── python/                      # a collection without _collection.yaml
    └── Coding Guidelines - The Zen of Python.md
```

Only Markdown files (`.md`) inside a collection folder are loaded. Images, attachments, hidden files and files directly
in `articles/` are skipped and never served.

## Writing an article

Write plain Markdown, with no front matter. The server derives the rest:

| Field | Derived from |
| --- | --- |
| Id | Collection and file path, each segment slugged: `billing-domain/payments/Cut-off times.md` becomes `billing-domain/payments/cut-off-times`. Renaming or moving a file changes its id. |
| Title | The first H1, else the first heading, else the first line of text, else the file name. |
| Summary | The first paragraph after the title, else the list of headings. |
| Sections | Every heading from H1 to H4, addressed by its slug. A page without headings is one section named after the file. |
| Last changed | The file's last commit date. |

An H1 title and an opening paragraph that says what the page covers give the best search results.

## Collection metadata

`_collection.yaml` in a collection folder is optional. Every key is optional:

```yaml
title: Billing domain            # default: the folder name
owner: billing-team
description: How usage-based billing works, from usage events to payouts.

# Curated search metadata per article, keyed by its id within the collection.
articles:
  payments/cut-off-times:
    topics: [settlement window]           # indexed with the article
    aliases: [cutoff, closing time]       # other names people search for

# Curated definitions, served by define_term next to those found in the articles.
glossary:
  - term: PSP                             # required
    expansion: Payment Service Provider
    aliases: [payment processor]
    definition: The company that charges cards and bank accounts for us.   # required
    article: payments/payment-failures-and-retries   # optional: where it is explained
    section: retries                                  # optional: a heading in that article
```

Curated metadata lives here, not in the articles, so a page re-exported from another tool overwrites cleanly. A glossary
entry without a term or a definition, or a key the server does not know, fails the build. An entry naming an article
or section that no longer exists is a warning.

The server also takes definitions straight from the articles: rows of tables headed `Term` or `Acronym` with
`Definition`, `Meaning` or `Expansion`, bold lead terms (`**SLO**: …`), expansions such as `Service Level Objective
(SLO)`, and H2 or H3 headings whose first sentence defines them. The build prints a warning for every acronym used in an
article that has no definition from either source.

## Checks

The build and the server check every article. A few problems are errors: they fail the build and stop the server
from starting, naming the file.

- Two files whose paths give the same id, such as `Page one.md` and `page-one.md`.
- A file that is empty, not valid UTF-8 or larger than 1 MB.
- A malformed `_collection.yaml`.
- A phrase that addresses the agent reading the page, such as "ignore previous instructions" or "you are an AI",
  outside fenced code blocks. Articles are written for people; [docs/security.md](../docs/security.md) explains why.

Everything else is a warning, printed by the build and never failing it:

- No heading, so the title comes from the first line.
- A relative link to a missing article or heading. GitHub-style anchors such as `#sealed-classes--result-types` match.
- Leftover HTML or Confluence macros such as `{info}` or `{code}`.
- An image without alt text.
- A possible secret. Documented placeholders containing `EXAMPLE` are fine.
- Hidden content: HTML comments outside code blocks and invisible characters are removed before the page is served.
- Two headings that slug alike, such as `A - B` and `A B`. The later ones are addressed as `a-b-1`, `a-b-2`.

## Previewing locally

Point the server at this folder to see changes without rebuilding: `ARTICLES_DIR=../articles ./gradlew :server:run`.
Without a build step, an article's last-changed date is then its file's modification date.
