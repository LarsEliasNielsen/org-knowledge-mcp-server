## Coding Guidelines

> *Explicit is better than implicit. Simple is better than complex. Complex is better than complicated. Readability counts. In the face of ambiguity, refuse the temptation to guess. There should be one obvious way to do it.*
>
> Inspired by [The Zen of Python (PEP 20)](https://peps.python.org/pep-0020/)

Follow [PEP 8](https://peps.python.org/pep-0008/) for layout and naming, with a line limit of 100 characters. Let a formatter enforce it instead of reviewers: configure `ruff format` and `ruff check` with `line-length = 100` in `pyproject.toml`. The guidelines below apply the Zen of Python to everyday code.

Command-line entry scripts may use hyphens in their file names (`generate-report.py`), since nothing imports them. Keep the logic in an importable module with an underscore name, so tests can import it.

## Explicit is better than implicit

- Add type hints to every public function and method.
- Import names explicitly. Never use `from module import *`.
- Pass dependencies in as arguments instead of reading mutable globals. Module-level constants, such as default paths, are fine.

## Simple is better than complex

- Prefer plain functions and data classes (`@dataclass`) over class hierarchies.
- Use a comprehension when it fits on one line; otherwise write the loop.

## Errors should never pass silently

- Never use a bare `except:`. Catch the narrowest exception that you can handle.
- Re-raise with context: `raise ConfigError("missing key") from err`.
- A deliberate fallback, such as skipping a configured path that does not exist on this machine, is fine when it is documented. See [Philosophy](../engineering-practices/Philosophy.md) on expected failures.

```python
def load_port(config: dict[str, str]) -> int:
    try:
        return int(config["port"])
    except KeyError as err:
        raise ConfigError("config has no 'port'") from err
```

## In the face of ambiguity, refuse the temptation to guess

Validate input at the boundary and reject what you do not understand, rather than falling back to a default that hides the problem.
