---
name: catalogue-articles
description: Draft curated search metadata for a collection of documentation articles under articles/ - per-article topics and aliases, and glossary entries - into the collection's _collection.yaml, for review in a pull request. Use when asked to catalogue, tag or add glossary entries for articles, or when the acronym coverage test lists acronyms without a definition.
---

# Catalogue articles

Draft the curated metadata in `articles/<collection>/_collection.yaml` for one collection, or for all of them. The
schema and the rules the build checks are in `articles/README.md` under "Collection metadata". Work on a local
checkout, on a branch; a person reviews the drafts in a pull request.

## Rules

- Never edit an article. Everything goes into `_collection.yaml`, so a re-exported page overwrites cleanly.
- Keep what is there. Add to existing `articles` and `glossary` entries; change one only when it is wrong, and say so
  in the pull request.
- Draft only what the articles support. A definition restates what an article says; for an acronym every developer
  knows (HTTP, JSON, UTC) a standard expansion and a one-line general definition are fine. Never invent facts about
  the organization, its systems or its numbers.
- Write for search: topics and aliases are the words people type, not the words already in the title and headings.

## Steps

1. Read `articles/README.md` and the collection's `_collection.yaml`, if any. Run `./gradlew :server:test --tests
   '*AcronymCoverageTest'` and note the acronyms it lists without a definition.
2. Read every article in the collection in full.
3. For each article, draft under `articles:`, keyed by its id within the collection (the path without `.md`, each
   segment lowercased with spaces as hyphens, such as `payments/cut-off-times` for `payments/Cut-off times.md`):
   - `topics`: 2 to 4 subjects the article answers questions about, phrased as a reader would ask, that its title
     and headings do not already say.
   - `aliases`: other names for its subject: synonyms, the terms other teams use, common misspellings or short forms.
     Leave it out when there are none.
4. Under `glossary:`, draft an entry for every term or acronym the collection's articles use without defining, and for
   every acronym the coverage test lists that this collection uses most:
   - `term` and `definition` (required), `expansion` for an acronym, `aliases` for other names.
   - `article` and `section`: where the term is explained or used most, when one article stands out.
   - Skip a term an article already defines in a glossary table, a bold lead line (`**Term**: …`), an expansion
     (`Service Level Objective (SLO)`) or a heading followed by a defining sentence: the server reads those.
5. Validate: `./gradlew test`. A malformed entry fails the build; a warning about an unknown article or section means a
   key is misspelled. Fix both. The acronym coverage test must list nothing for the collections you catalogued; remove
   any acronym now defined from its `PENDING` set.
6. Commit the `_collection.yaml` files only (plus the `PENDING` change), and open a pull request that lists, per
   collection, the entries drafted and anything you were unsure about, so the reviewer knows where to look.

## Example

```yaml
articles:
  payments/cut-off-times:
    topics: [which day a late payment settles, daylight saving and settlement]
    aliases: [cutoff, closing time]

glossary:
  - term: PSP
    expansion: Payment Service Provider
    definition: The external company that charges cards and bank accounts for us and pays the money out.
    article: billing-glossary
    section: payments-and-settlement
```
