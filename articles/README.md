# Articles

Free-form documentation served by the knowledge MCP server as reference material: how things work and how people
work. Articles never become rules; rules live in `knowledge/`. This README is not served.

## Layout

Each top-level folder is a collection. Sub-folders inside a collection are fine and only group pages.

```text
articles/
├── billing-domain/              # collection "billing-domain"
│   ├── _collection.yaml         # optional collection metadata
│   ├── Billing Glossary.md
│   └── payments/
│       └── Cut-off times.md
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
```

## Previewing locally

Point the server at this folder to see changes without rebuilding: `ARTICLES_DIR=../articles ./gradlew :server:run`.
Without a build step, an article's last-changed date is then its file's modification date.
