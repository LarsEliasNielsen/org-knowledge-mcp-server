# Sample project

A minimal project repo wired to the knowledge server, matching the example rules in `rules/`. Copy these files into
a real project repo and adjust them:

| File | Purpose |
|---|---|
| `.rules.yaml` | The project manifest: team, languages, frameworks, and overrides of shared rules. |
| `docs/rules/*.md` | Project docs that extend or replace shared rules (`error-handling.md` extends `EXT-ERR-001`). |
| `CLAUDE.md` | Tells Claude Code to call `get_guidelines` with the manifest and to give project docs precedence. |
| `.mcp.json` | Registers the knowledge server for Claude Code in this directory. |

The manifest names example rule ids. Once you replace the example rules with your own, update `.rules.yaml` to match,
or `get_guidelines` returns a warning for each override of a rule that does not exist. See the repo
[README](../../README.md#connect-claude-code) to try it.
