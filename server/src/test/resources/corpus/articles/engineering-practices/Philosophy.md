## Philosophy

- **Explicit over implicit.** If something is not obvious from the types and names, it should be made explicit through naming, type signatures, or a short comment explaining *why*, not *what*.
- **Simple over clever.** A straightforward solution that is easy to read is always preferable to a clever one that is hard to reason about.
- **Correctness over performance.** When the code handles money or other business-critical data, it must be correct first. Optimize only when you have a measured problem.
- **Design for change.** The cost of a wrong abstraction is higher than the cost of a little duplication. Don't abstract until the pattern is clear.
- **Errors should never pass silently.** Invalid state must not be representable. Fail fast, loudly, and with a meaningful message.

## Expected failures are not errors

Some failures are part of normal operation: a client closes its connection, a user denies a permission, an optional config path does not exist on this machine. Handling them quietly is correct, as long as it is deliberate:

- the behavior is documented, in the code or the user-facing docs;
- anything unexpected in the same place, such as a permission error or a malformed file, is still reported;
- a debug-level log line is left where the cause may need diagnosing later.

Silently falling back to a default for input that *is* wrong, such as an unreadable config file, is still an error passing silently.
