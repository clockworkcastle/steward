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
- **A refused call answers 503 by itself** in any Spring web app, with the reason and a `Retry-After`, the way
  Spring recommends: an exception that is an `ErrorResponse`, rendered as a Problem Detail (RFC 9457) by Spring's
  own handling. **BREAKING:**
  `Steward.Refused` is no longer an `IllegalStateException` (it becomes Spring's `ErrorResponseException`); code
  that catches `IllegalStateException` for refusals must catch `Steward.Refused`. Its message stays the plain reason.
- **Allowances in `application.yaml`**, no class needed: `steward.allowances.scores-api.limit: 1000` and so on.
  Beans still work; a name declared both ways stops the app at start-up.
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
No new dependencies (Spring's `ErrorResponseException` is in spring-web, already used). Apps catching
`IllegalStateException` for refusals need a one-line change when they move to 0.2.0.
