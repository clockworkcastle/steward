## Context

Quartermaster's `Offers` (actions by name, offers for one action or a plan on one API), `Breakdowns` (Calls by action
name) and `OfferAnswer` (the offer flattened for JSON) are Steward logic in the template. Steward's Actuator endpoint
already does its own Calls lookup, keyed by API and action. Steward 0.12 is one jar with Spring optional; Spring parts
load only from `StewardAutoConfiguration` under `@ConditionalOn…`.

## Goals / Non-Goals

Goals: Steward answers everything a page needs about allowances and costs; any Spring Boot app gets it; plain Java
keeps the logic. Non-goals: spending over HTTP, a pluggable answer format, authentication.

## Decisions

1. **Logic in plain Java (`Actions`), web on top.** `Actions.of(steward, actions, calls)` is plain Java; the controller
   only maps URLs to it. A plain-Java app gets the same answers by calling `Actions`. Alternative (logic in the
   controller) would tie it to Spring.
2. **Action names are unique in an app.** As Quartermaster does today: two actions or two `Calls` with one name fail at
   start, naming it. The Actuator's `{resource}/{action}` path stays and checks the action is on that API.
3. **Steward's own records, not a configurable format.** `Confirmation(ask, why, choices, usage)`, `Choice(kind,
   units, cost, fits, text, parts)`, `Part(action, units)`: the same fields as Quartermaster's `OfferAnswer` today, so
   its kit reads them unchanged. An app wanting another format sets `steward.web.enabled: false` and writes its own
   controller over `Actions`. A format setting was rejected: it makes Steward know every app's format.
4. **Base path is a setting** (`steward.web.base-path`, default `/steward`), like Actuator's
   `management.endpoints.web.base-path`. Quartermaster will set `/api/steward`.
5. **Loaded only in a servlet web app with Spring MVC** (`@ConditionalOnWebApplication(SERVLET)`,
   `@ConditionalOnClass(RestController)`, `@ConditionalOnProperty(steward.web.enabled, matchIfMissing = true)`).
   Plain Java and non-web Spring apps load none of it (`NoWebTest`).
6. **Read and plan only.** Every endpoint is a GET except `POST {base}/confirmation`, which takes a body but spends and
   holds nothing (a confirmation reserves nothing, as today).
7. **Errors through ProblemDetail**: `IllegalArgumentException` → 400 via a `@RestControllerAdvice` scoped to the
   controller (`assignableTypes`), so it doesn't change the app's own error handling.

## Risks / Trade-offs

- Exposing endpoints by default in every Spring Boot web app: they read only, and the app listens where it chooses.
  Documented, with the off switch. Alternative (off by default) means every app must find the setting.
- Unique action names across APIs is stricter than Actuator's key: fine for the apps we have; the error says which.

## Migration Plan

Additive in 0.12. Quartermaster and the betting app move in their own changes; then their copies go.
