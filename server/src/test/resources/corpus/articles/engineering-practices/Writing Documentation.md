# Writing Documentation

Documentation exists to answer a question someone will have. Before writing a page, name the reader and the question; if you cannot, the page is not needed.

## Kinds of documentation

| Kind | Answers | Example |
| --- | --- | --- |
| Tutorial | How do I get started? | Running the service locally for the first time |
| How-to guide | How do I do this task? | Issuing a credit note |
| Reference | What exactly is this? | API endpoints, configuration keys, glossaries |
| Explanation | Why is it like this? | Why downgrades wait until the next billing period |

Keep the kinds apart. A how-to guide that stops to explain the history of the design loses the reader who just wants the steps.

## Where documentation lives

- **In the code**: comments explain *why*, never *what*. Public APIs get doc comments.
- **In the repository**: README, architecture overview, how-to guides for developers. Updated together with the code.
- **In articles**: domain knowledge and processes that outlive a single repository, such as the [Billing Glossary](../billing-domain/Billing%20Glossary.md).
- **In ADRs**: decisions and their reasons, written once and not edited afterwards. See the [Glossary of Engineering Acronyms](Glossary%20of%20Engineering%20Acronyms.md) for ADR.

## Writing style

### Structure

- Start with the answer. Put background after it, or link to it.
- One topic per page. Split a page when its headings stop belonging together.
- Use headings that say what the section contains, so a reader can scan the outline.

### Sentences

- Short sentences, active voice, present tense.
- Use the terms from the glossary, and the same term for the same thing throughout.
- Write out a domain or project acronym the first time a page uses it: "payment service provider (PSP)". Acronyms every developer knows, such as JSON, URL, HTTP or UTC, need no expansion.

### Lists and tables

Use numbered lists for steps, bullets for unordered items, and prose for reasoning: bullets hide how ideas connect. Consider a table when items share several short attributes. Long values such as paths or URLs read better as a list, especially in output meant for agents or narrow terminals.

## Keeping documentation current

- Update the documentation in the same change as the code it describes.
- Delete pages that are no longer true. A wrong page is worse than a missing one.
- Never link from a committed page to a file that is not committed, such as a local note or a gitignored file.
- In a shared repository, every page has an owner, who reviews it when the code around it changes. In a repository with one maintainer, that is the maintainer.
