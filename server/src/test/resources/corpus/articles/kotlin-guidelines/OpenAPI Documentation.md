# OpenAPI Documentation

Every HTTP endpoint must be fully documented with OpenAPI 3 annotations (springdoc-openapi). Documentation is not optional: treat it as part of the definition of done for any endpoint.

## Controller annotations

```kotlin
@Tag(name = "Usage Events", description = "Idempotent ingestion of raw usage events")
@RestController
class UsageEventController {

    @Operation(
        summary = "Short title shown in the Swagger UI endpoint list",
        description = "Longer explanation including idempotency behaviour, side effects, and error conditions.")
    @ApiResponses(
        ApiResponse(
            responseCode = "201",
            description = "...",
            content = [Content(schema = Schema(implementation = UsageEventResponse::class))]),
        ApiResponse(
            responseCode = "400",
            description = "...",
            content = [Content(schema = Schema(implementation = ErrorResponse::class))]),
        ApiResponse(
            responseCode = "409",
            description = "...",
            content = [Content(schema = Schema(implementation = ErrorResponse::class))]),
    )
    @PostMapping
    fun create(/* ... */): ResponseEntity<UsageEventResponse> { /* ... */ }
}
```

- `@Tag` goes on the **class** and groups endpoints in the Swagger UI.
- `@Operation` goes on each **handler method**. Always fill in both `summary` (one line) and `description` (full contract, including error cases).
- `@ApiResponse` must be listed for **every status code** the endpoint itself can return, including 4xx. Include the `content`/`schema` so Swagger renders the response body shape.

Two exceptions keep the documentation useful instead of noisy:

- `401` and `403` sent by Spring Security before the controller runs have no body. List them without `content`, or document them once for all secured endpoints.
- A generic `500` applies to every endpoint. Document it once, globally, instead of on each method.

## Request and response class annotations

When a project uses **kotlinx-serialization** instead of Jackson, springdoc cannot auto-detect schemas from property types. Every field on every request and response class must then carry `@Schema`:

```kotlin
@Schema(description = "Request body for recording a usage event")
data class CreateUsageEventRequest(
    @Schema(
        description = "Unique identifier of the customer",
        example = "customer-123")
    val customerId: String,
    // ...
)
```

- `description` - what the field represents in domain terms.
- `example` - a realistic, concrete value. Do not use placeholder strings like `"string"` or `"value"`.

## Accessing the documentation

springdoc serves the documentation at these default paths:

| Interface | URL (default port) |
| --- | --- |
| Swagger UI | `http://localhost:8080/swagger-ui.html` |
| Raw OpenAPI JSON | `http://localhost:8080/v3/api-docs` |

Configuration lives under the `springdoc` key in `application.yaml`. Decide per environment whether these endpoints are exposed; production services often disable them or put them behind authentication.
