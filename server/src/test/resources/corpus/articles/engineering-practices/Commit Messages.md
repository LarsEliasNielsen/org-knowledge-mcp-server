# Commit Messages

A commit message explains a change to someone reading `git log` a year from now, without the pull request at hand. The diff shows *what* changed; the message says *why*.

## Format

```text
Reject usage events with a future timestamp

Product services with a skewed clock sent events dated hours ahead,
which landed in the next billing period. Events more than 5 minutes
in the future are now rejected with 400.
```

### Subject line

- Imperative mood: "Reject usage events", not "Rejected" or "Rejects". Read it as "If applied, this commit will ...".
- At most 72 characters, ideally under 50.
- Capitalised, no trailing full stop.
- Describes the effect, not the activity: "Fix rounding of tiered prices", not "Update PricingService.kt".

### Body

- Separated from the subject by one blank line.
- Wrapped at 72 characters.
- Explains the problem, why this approach, and anything surprising. Leave out what the diff already says.
- Optional for changes whose subject says it all.

## One change per commit

A commit holds one logical change. Keep refactorings, formatting and behaviour changes in separate commits, so each one can be reviewed and reverted on its own.
