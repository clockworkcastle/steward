# Design

## Context

`Endpoints` already wraps an HTTP interface's client (a JDK proxy over Spring's) and reads its methods by reflection.
`Endpoint` takes a method's path and parameter names from Spring's web annotations. The hand-call builder (this change,
not released) duplicated that engine for calls without an interface, and could only take one typed argument.

## Goals / Non-Goals

**Goals:** one engine and one set of annotations for every client; any number of parameters; counting once.

**Non-Goals:** cost learning from an SDK that hides the API's numbers; changing `@Spends` or the guards beyond counting
once.

## Decisions

- **A plain interface is an API.** `Endpoint.isApi` also accepts an interface with `@StewardEndpoints`; every one of its
  abstract methods is an endpoint. Its path is null, its parameter names are the Java names (compiled with
  `-parameters`, as Spring Boot does), its name is `ScoresCalls.odds`.
- **The app's class is the client.** `Endpoints.register(api, impl, resource)` (and, in Spring Boot, the existing
  post-processor, for beans whose interface has `@StewardEndpoints`) wraps it in the same proxy. Spring Boot reads the
  allowance from `@StewardEndpoints`; an HTTP group's still comes from its name.
- **Counting once.** `Endpoints.once` binds `Declared.GUARDED` (as the builder did); after the app's method returns, if
  no guard counted it, Steward counts it at its cost, or through `Answers.answered` with `@CountFrom`'s number.
- **`@CountFrom(expression)`**: SpEL over `#response`, giving the API's remaining count.
- **Rules by name.** `Allowance.CALL_RULE + name` (from this change) now names an endpoint's `Api.method`, used when it
  has no path.
- **Spring web out of `Endpoints`.** `configureGroup` (which needs `RestClient`) moves to the auto-configuration, so
  `Endpoints` loads with `spring-expression` and `spring-tx` alone; `Endpoint` reads Spring's web annotations only if
  they're on the class path.
- **Removed**: `HandCall`, `HandCalls` and `steward.call(resource, name)` (never released). Kept: `CallBuilder`
  (one-off), `Fetches`, `FetchWork`, and the rules by name.

## Risks / Trade-offs

- **Expressions are strings**: a typo stops the start (named), not the compiler.
- **Two pieces per API** for SDKs and `HttpClient` (the interface and the class); the HTTP tab has Spring write the class.
- **Spring's expression and transaction jars** for these, without Spring Boot.
