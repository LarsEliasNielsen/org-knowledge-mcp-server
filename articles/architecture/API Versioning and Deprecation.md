# API Versioning and Deprecation

An API is a promise. Consumers build on it and deploy on their own schedule, so every change must either keep the promise or give them time to adapt.

## Compatible and breaking changes

### Compatible

- Adding an endpoint.
- Adding an optional request field.
- Adding a response field. Consumers must ignore fields they do not know.
- Adding a value to an enum in a response, **if** consumers were told to expect new values.

### Breaking

- Removing or renaming an endpoint, field or enum value.
- Making an optional request field required.
- Changing a field's type or meaning, such as an amount from major to minor units.
- Changing status codes or error formats.

Contract tests show which consumers a breaking change affects; see [Contract Testing for APIs](../testing/Contract%20Testing%20for%20APIs.md).

## Versioning

Version in the URL path, with the major version only: `/v1/invoices`, `/v2/invoices`. Compatible changes never create a new version.

| Approach | Example | Verdict |
| --- | --- | --- |
| URL path | `/v2/invoices` | Use this: visible in logs, easy to route and cache. |
| Header | `Accept: application/vnd.example.v2+json` | Cleaner in theory, but hidden and easy to forget. |
| Query parameter | `/invoices?version=2` | Avoid: mixes versioning with filtering. |

Run old and new versions side by side, both backed by the same use cases. The version lives in the API adapter only, never in the domain.

## Deprecation

### Announcing

When a version or endpoint is deprecated:

1. Mark it `deprecated: true` in the OpenAPI document. See [OpenAPI Documentation](../kotlin-guidelines/OpenAPI%20Documentation.md).
2. Return the `Deprecation` header (RFC 9745) and the `Sunset` header (RFC 8594) with the removal date on every response.
3. Tell known consumers directly, with the migration steps.

```http
HTTP/1.1 200 OK
Deprecation: @1767225600
Sunset: Thu, 01 Jul 2027 00:00:00 GMT
Link: <https://api.example.com/docs/migrate-to-v2>; rel="deprecation"
```

### Sunset period

At least six months between announcing and removing a public API version; for internal APIs, as long as the slowest consumer needs, agreed with them.

### Removing

Track calls to the deprecated version per consumer. Remove it when traffic has reached zero, or at the sunset date after the remaining consumers have been warned twice. After removal, return `410 Gone` with a link to the migration guide for a while, rather than `404`.
