# Proposal

## Why

Calls made without Spring's HTTP interface (a vendor's SDK, Java's `HttpClient`) should do everything an endpoint does,
described the same way. The builder (`steward.call(resource, name)`) got close, but needed a record for any call with
several values and so never matched an interface method. An interface does: any number of parameters, and the same
annotations whichever client makes the call.

## What Changes

- **Annotated interfaces for every client.** An interface of the calls the app uses, with Steward's annotations
  (`@Cost`, `@Importance`, `@StaleAfter`, `@SaveWith`, `@Pages`, `@ForEach`, `@With`, `@StepByStep`), implemented by the
  app's own class that makes each call (through the SDK, or a wrapped `HttpClient`). Steward wraps that class as it
  wraps Spring's HTTP client: checked, counted, saved, noted, read, planned. Any number of parameters, no records.
- **Registering it.** `@StewardEndpoints("scores-api")` on the interface: in Spring Boot, a bean implementing it is wrapped;
  without, `endpoints.register(ScoresCalls.class, new SdkScoresCalls(sdk), "scores-api")`.
- **Counting.** A call made through a guard (a wrapped `HttpClient`) is counted there, from the API's headers; otherwise
  Steward counts it, at its cost, or from `@CountFrom("#response.usage().remaining()")` when an SDK shows the API's count.
- **Rules by name.** A `stale-after` rule can name a method (`call: ScoresCalls.odds`) as well as a path.
- **Kept**: `steward.call(resource)` for one-off calls (`.cost`, `.importance`, `.costAtMost`, `run`); the `spend`
  forms, deprecated until 1.0.
- **Removed (never released)**: the hand-call builder (`steward.call(resource, name).fetch(...)`, `HandCall`,
  `HandCalls`).
- **Docs**: the Java HttpClient and Vendor SDK tabs show the same interface as the HTTP tab (less Spring's request
  annotations) and the class that makes the calls; Fetching's "Without An Interface" page goes.

Out of scope: learning costs from an SDK that hides the API's numbers (nothing to read); changing `@Spends`.

## Capabilities

### New Capabilities

### Modified Capabilities
- `api-allowance`: endpoints from any annotated interface, implemented by the app; one-off calls; the `spend` forms
  until 1.0.

## Impact

- **Code**: `Endpoint` reads plain interfaces as well as HTTP ones (no path; its name for rules); `Endpoints` wraps the
  app's implementation and counts calls no guard counted; its Spring-web parts move out, so the expression and
  transaction jars are all it needs; a Spring Boot post-processor for `@StewardEndpoints` beans; `HandCall`/`HandCalls` go.
- **Dependencies**: apps without Spring that use this need `spring-expression` and `spring-tx` (as the HTTP interface
  without Spring Boot does); one-off calls need nothing.
- **Apps**: nothing released changes.
