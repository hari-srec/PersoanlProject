# BakeFlow – Error Response Format

> **Created:** Phase 2 (07-Dec-2026) · **Status:** Implemented · **Decisions:** [ADR-028](../02-system-design/design-decisions.md#adr-028--rest-api-conventions) · **Requirements:** NFR-38, NFR-45

Every error returned by the BakeFlow API, whether from a controller, validation, Spring MVC or Spring Security, uses the same JSON shape. It follows **RFC 9457 "Problem Details for HTTP APIs"**, with three extra properties: `code`, `traceId` and `errors`. Module API documents list only their own error codes and refer to this page for the format.

## Table of Contents

1. [The Shape](#1-the-shape)
2. [Fields](#2-fields)
3. [Shared Error Codes](#3-shared-error-codes)
4. [What Produces Each Error](#4-what-produces-each-error)
5. [Correlation ID and traceId](#5-correlation-id-and-traceid)
6. [Adding Module Error Codes](#6-adding-module-error-codes)
7. [Frontend Handling](#7-frontend-handling)
8. [Where It Is Implemented](#8-where-it-is-implemented)

---

## 1. The Shape

Content type: `application/problem+json`.

**Validation failure (400):**

```json
{
  "type": "urn:bakeflow:problem:shared-validation-failed",
  "title": "Validation failed",
  "status": 400,
  "detail": "One or more fields are invalid.",
  "instance": "/api/v1/branches/1/stock-receipts",
  "code": "SHARED_VALIDATION_FAILED",
  "traceId": "3f6b2a9c-1d4e-4a7b-9c2f-8e5d1a0b7c64",
  "errors": [
    { "field": "quantity", "message": "must be greater than 0" },
    { "field": "expiresAt", "message": "must not be null" }
  ]
}
```

**Business rule (example from a later module, 409):**

```json
{
  "type": "urn:bakeflow:problem:inventory-insufficient-stock",
  "title": "Insufficient stock",
  "status": 409,
  "detail": "Only 3 units of Chocolate Pastry are available at Anna Nagar.",
  "instance": "/api/v1/branches/1/pos/bills",
  "code": "INVENTORY_INSUFFICIENT_STOCK",
  "traceId": "8f2c1a7e4b9d4c21",
  "errors": []
}
```

**Unexpected server error (500)**, which never contains exception messages or stack traces:

```json
{
  "type": "urn:bakeflow:problem:shared-internal-error",
  "title": "Internal server error",
  "status": 500,
  "detail": "An unexpected error occurred. Quote the traceId when reporting it.",
  "instance": "/api/v1/system/info",
  "code": "SHARED_INTERNAL_ERROR",
  "traceId": "8f2c1a7e4b9d4c21",
  "errors": []
}
```

## 2. Fields

| Field | Always present | Meaning |
|-------|----------------|---------|
| `type` | Yes | `urn:bakeflow:problem:` + `code` in lower-case kebab-case. A URN, not an `https` URL, because there is no public documentation site to link to (accepted deviation, Phase 2). It identifies the problem type and never changes for a given `code` |
| `title` | Yes | Short, fixed English summary of the problem type (from the error code) |
| `status` | Yes | HTTP status code, the same as the response status |
| `detail` | Yes | Human-readable explanation of **this** occurrence. Safe to show to users for 4xx errors; for 500 it is always the fixed text above |
| `instance` | Yes | Request path that failed (no query string) |
| `code` | Yes | **Stable, machine-readable error code.** The frontend switches on this, never on `title` or `detail` |
| `traceId` | Yes | The request's correlation ID (section 5). Operators use it to find the log lines |
| `errors` | Yes (may be `[]`) | Field-level problems, each `{ "field": "...", "message": "..." }`. `field` is the JSON property path (for example `lines[0].quantity`) or a parameter name |

## 3. Shared Error Codes

Defined in `com.bakeflow.shared.error.SharedErrorCode`. Module-specific codes are listed in each module's API document.

| `code` | HTTP status | `title` | Typical cause |
|--------|-------------|---------|---------------|
| `SHARED_VALIDATION_FAILED` | 400 | Validation failed | Bean Validation failed on a body, parameter or path variable; a required parameter is missing; a parameter has the wrong type |
| `SHARED_MALFORMED_REQUEST` | 400 | Malformed request | Body missing or not valid JSON; any other client error Spring raises that has no specific code |
| `SHARED_UNAUTHORIZED` | 401 | Authentication required | No valid credentials |
| `SHARED_FORBIDDEN` | 403 | Access denied | Authenticated but not allowed |
| `SHARED_RESOURCE_NOT_FOUND` | 404 | Resource not found | Unknown path, or `ResourceNotFoundException` (also used for another organization's data, so existence is not revealed) |
| `SHARED_METHOD_NOT_ALLOWED` | 405 | Method not allowed | Wrong HTTP method; the response has an `Allow` header |
| `SHARED_NOT_ACCEPTABLE` | 406 | Not acceptable | The `Accept` header asks for a type the endpoint cannot produce |
| `SHARED_UNSUPPORTED_MEDIA_TYPE` | 415 | Unsupported media type | Body is not `application/json` |
| `SHARED_CONFLICT` | 409 | Conflict | Generic state conflict (modules should prefer a specific code) |
| `SHARED_DATA_CONFLICT` | 409 | Data conflict | *(from 3.1 slice 4)* A database constraint rejected the change (duplicate key, MySQL 1062; check constraint, MySQL 3819). `detail` is generic; no SQL, table, constraint or value is ever returned |
| `SHARED_BUSINESS_RULE_VIOLATION` | 422 | Business rule violation | Generic rule violation (modules should prefer a specific code) |
| `SHARED_INTERNAL_ERROR` | 500 | Internal server error | Any unexpected exception; details only in the logs |

## 4. What Produces Each Error

| Source | Status / code | `detail` |
|--------|---------------|----------|
| A `BakeFlowException` subclass thrown by application code | From its `ErrorCode` | The exception message (written for users) |
| `ResourceNotFoundException("Product", 42)` | 404 `SHARED_RESOURCE_NOT_FOUND` | `Product 42 was not found.` |
| `BusinessRuleException(code, message)` | The code's status; **only 409 or 422 codes are accepted** (others throw `IllegalArgumentException` at construction) | The message |
| `@Valid` request body fails | 400 `SHARED_VALIDATION_FAILED`, one `errors` entry per field (object-level errors use the object name as `field`) | `One or more fields are invalid.` |
| `@Validated` parameter or method validation fails | 400 `SHARED_VALIDATION_FAILED` | Same |
| Missing required query parameter | 400 `SHARED_VALIDATION_FAILED`, `errors: [{field, "is required"}]` | Same |
| Parameter of the wrong type (`/products/abc`) | 400 `SHARED_VALIDATION_FAILED`, `errors: [{field, "has an invalid value"}]` | Same |
| Body missing or invalid JSON | 400 `SHARED_MALFORMED_REQUEST` | `The request body is missing or is not valid JSON.` |
| No, invalid, expired or wrong-type token (Spring Security entry point) | 401 `SHARED_UNAUTHORIZED` + `WWW-Authenticate: Bearer` (no `error_description`) | `Authentication is required.` – always the same; the reason is logged at DEBUG only |
| Access denied (Spring Security) | 403 `SHARED_FORBIDDEN` | `You do not have permission to access this resource.` |
| Unknown path | 404 `SHARED_RESOURCE_NOT_FOUND` | `No endpoint exists at this path.` |
| Wrong method | 405 `SHARED_METHOD_NOT_ALLOWED` + `Allow` header | `Method DELETE is not supported for this endpoint.` |
| Unacceptable `Accept` header | 406 `SHARED_NOT_ACCEPTABLE` | `The requested response type is not available.` |
| Wrong `Content-Type` | 415 `SHARED_UNSUPPORTED_MEDIA_TYPE` | `Content type is not supported. Use application/json.` |
| Any other exception | 500 `SHARED_INTERNAL_ERROR`; the full exception is logged at ERROR level with the correlation ID | Fixed text (section 1) |

**Phase 2 note:** until module 3.1, the temporary security configuration denies every path except health, OpenAPI/Swagger and `/api/v1/system/**`, so any business URL currently returns **401** in this format.

## 5. Correlation ID and traceId

- The client **may** send `X-Correlation-Id`. It is accepted if it matches `^[A-Za-z0-9._-]{8,64}$`; otherwise, or when it is missing, the server generates a random UUID.
- The server **always** returns `X-Correlation-Id` on the response, puts it in the logging context (MDC key `correlationId`) for every log line of the request, and copies it into `traceId` in error bodies.
- The frontend sends a fresh `crypto.randomUUID()` per request and shows `traceId` in error messages, so users can quote it.
- It is also stored in `audit_log.correlation_id`, linking audit entries to logs.

## 6. Adding Module Error Codes

1. Create an enum in the module, for example `com.bakeflow.inventory.domain.InventoryErrorCode implements ErrorCode`, with `code()` returning `"INVENTORY_" + name()`.
2. Choose the status deliberately: 404 for "not found / not yours", 409 for state conflicts (insufficient stock, concurrent change, idempotency key in progress), 422 for valid requests that break a business rule.
3. Throw `BusinessRuleException`, `ResourceNotFoundException`, or a module subclass of `BakeFlowException`. Do not write a new `@ExceptionHandler`.
4. List the new codes, their status and an example `detail` in the module's API document.
5. Never put requirement IDs, stack traces, SQL or personal data in `detail`.

## 7. Frontend Handling

`frontend/src/shared/lib/apiError.ts` converts every failed request into an `ApiError` (a subclass of `Error`) with `status`, `code`, `title`, `traceId` and `fieldErrors` (from `errors`); `detail` becomes the error's `message`:

| Situation | `ApiError` |
|-----------|-----------|
| Problem Details body | Fields copied from the body |
| Network failure or timeout (no response) | `status: 0`, `code: "NETWORK_ERROR"` |
| A response that is not Problem Details (for example a proxy error page) | `code: "UNKNOWN_ERROR"`, `traceId` from the `X-Correlation-Id` response header if present |

TanStack Query retries only network errors and 5xx responses, at most twice; 4xx responses are never retried.

## 8. Where It Is Implemented

| Class / file | Role |
|--------------|------|
| `shared/error/ErrorCode`, `SharedErrorCode` | Error code contract and shared codes |
| `shared/error/BakeFlowException`, `ResourceNotFoundException`, `BusinessRuleException` | Exceptions application code throws |
| `shared/error/ProblemDetailFactory` | Builds every body (type, title, `code`, `traceId`, `errors`) |
| `shared/error/GlobalExceptionHandler` | `@RestControllerAdvice` for controller and MVC errors |
| `shared/security/ProblemDetailsSecurityHandler` | 401 and 403 raised by the security filter chain, before any controller |
| `shared/web/CorrelationIdFilter`, `CorrelationId` | Correlation ID handling |
| `GlobalExceptionHandlerTest`, `CorrelationIdFilterTest`, `SecurityConfigTest` | Tests for the behaviour on this page |
