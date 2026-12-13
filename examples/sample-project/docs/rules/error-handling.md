# Error handling in the payment client adapter

Extends shared rule EXT-ERR-001 (translate client errors at the adapter) for this project.

On top of returning a sealed failure type from the adapter:

- Map the payment client's numeric error codes to `PaymentFailure` cases in one `when` expression, so an unknown
  code fails the build when the client library adds one.
- Log the original exception once, with the payment id, inside the adapter.
