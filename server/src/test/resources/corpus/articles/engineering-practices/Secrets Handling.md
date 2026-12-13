# Secrets Handling

A secret is anything that grants access: passwords, API keys, tokens, private keys, connection strings with credentials. Secrets live in the secret store and nowhere else.

## Where secrets live

- **Production and staging**: the secret store. Services receive secrets as environment variables at startup.
- **Local development**: a file listed in `.gitignore`, filled with development credentials only, such as a `.env` file or a Spring `application-local.yaml`. Never copy a production secret to a laptop.
- **CI**: the CI system's secret variables, scoped to the jobs that need them.

## Never in the repository

Not in code, not in configuration files, not in tests, not in documentation. Examples use obvious placeholders:

```yaml
psp:
  api-key: ${PSP_API_KEY}            # read from the environment
  # api-key: sk_test_EXAMPLE_ONLY    # placeholder in docs, never a real key
```

Cloud providers publish example keys for documentation, such as AWS's `AKIAIOSFODNN7EXAMPLE`. Use those rather than inventing realistic-looking ones.

### Pre-commit scanning

Every repository whose code handles credentials runs a secret scanner, such as gitleaks, in a pre-commit hook, and in CI where the repository has CI. A finding fails the commit or the build. If it is a false positive, add it to the scanner's allow-list in the same change, with a comment explaining why.

A repository that handles no credentials at all, such as a small local tool, can skip the scanner; keeping `.gitignore` entries for local config files is enough.

## When a secret leaks

A secret that reached a repository, a log, a ticket or a chat is compromised, even if the commit was reverted or the message deleted. Git history and chat archives keep it.

1. Rotate the secret immediately: create a new one, deploy it, revoke the old one.
2. Check the access logs of the affected system for use of the old secret.
3. Report the incident to the security team.
4. Remove the secret from history only after it is rotated; removing it does not make it safe.

## In logs and errors

- Never log secrets, tokens or full request headers.
- Never log card numbers (PAN) or other payment data; see PCI DSS in the [Glossary of Engineering Acronyms](Glossary%20of%20Engineering%20Acronyms.md).
- Mask identifiers you need for debugging: show the last four characters only.
