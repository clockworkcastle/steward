# Proposal: Steward 0.2

## Why

Using 0.1.0 in the betting app and reading its docs showed five gaps: the count can drift from the API's with no
way to notice or put it right on its own; "guard" reads as if it protects your own API; a refused call is a 500
unless every app writes a handler; a simple allowance needs a class; and "does a whole match fit?" only has the
average, which half of real matches go over.

## What Changes

- **Re-checked when old.** An allowance with a usage check (`usage()`) is asked again when the API's own number is
  older than its re-check time (15 minutes by default), at the moment a decision needs it: before a call is checked,
  an estimate or how many more fit. Then a fresh answer's headers keep it current, so an API that sends them is
  hardly ever re-checked; one that doesn't, a call made around Steward, or another app on the same key is put right
  within the re-check time. Works the same in the database and in memory. A failed check keeps Steward's own count
  and warns. Not "every 15 minutes": nothing while the app is quiet, and never while answers carry headers. A usage
  check that the API charges for is counted (`usageCost()`, default 0), and `recheckAfter()` can be made longer or
  switched off.
- **`AllowanceInterceptor`** is the new name for `StewardGuard` (Spring's word for what runs around each outgoing
  request). `StewardGuard` keeps working, deprecated, until 1.0.
- **A refused call answers 503 by itself** in any Spring web app, with the reason as a Problem Detail (RFC 9457)
  and a `Retry-After`: Steward adds a standard `@RestControllerAdvice` in web apps only, after the app's own
  handlers. `Steward.Refused` stays an `IllegalStateException` (nothing breaks) and spring-web stays optional, so
  an app using Steward for a database or AI tokens needs no web jars. (Decided over extending
  `ErrorResponseException`, which would have made spring-web required and broken code catching
  `IllegalStateException`.)
- **Allowances in `application.yaml`**, no class needed: `steward.allowances.scores-api.limit: 1000` and so on.
  Beans still work; a name declared both ways stops the app at start-up.
- **The limit from "used" headers:** `Headers...withUsed("x-requests-used")` for APIs that report what's used and
  left but not the limit (The Odds API): the limit is left + used, after every answer. The configured limit is the
  fallback until the API says its own, and the docs say so.
- **A refusal from the API puts the count right.** When the API refuses a call (a 429, or a status the allowance names
  as "allowance used up") its headers are read as now; without them, Steward re-checks the usage endpoint at once if
  there is one, else treats the allowance as empty until the reset (or the `Retry-After`), so it stops sending calls
  that will only be refused.
- **A single jump is reported:** when the API's count falls well beyond the calls Steward counted since its last
  answer, a warning (and a log line, names and numbers only) asks whether another app is using the key.
- **A cautious estimate:** besides the likely (average) cost, the most a run has cost lately (the highest of the
  last 10 under the same settings), so an app can check "does a whole match fit?" against a busy match.
- Version 0.2.0; README and docs updated (the interceptor, re-checks, yaml allowances, 503, cautious estimates).

Out of scope: `fetchOrSaved` (deciding between saved and fresh data: a separate change with Quartermaster's
database cache); holding calls aside for a followed match; Maven Central; moving Quartermaster and the betting app
onto 0.2.0 (their own small changes, after this one).

## Capabilities

### New Capabilities

None.

### Modified Capabilities

- `api-allowance`: allowances declared in configuration; refusals answered as 503; the HTTP client's interceptor;
  re-checked when old; the most a run has cost.

## Impact

Steward only: `Steward`, `Allowance` (re-check time), a new `AllowanceInterceptor` (`StewardGuard` extends it,
deprecated), `StewardAutoConfiguration` (allowances from configuration), `Steward.Refused`. Tests:
`StewardGuardTest` becomes `AllowanceInterceptorTest`, plus re-check, configuration and cautious-estimate tests.
No new dependencies (spring-web stays optional; Spring Boot's web starter for tests only). Nothing breaks for apps
moving to 0.2.0.
