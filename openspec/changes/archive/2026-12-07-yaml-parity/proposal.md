# Proposal

## Why

An allowance in `application.yaml` can't yet do everything an `Allowance` class can, so the docs' Options table has
"class only" rows and an app needing one of them has to write a class. A setting should be a setting, wherever it's
declared.

## What Changes

`steward.allowances.<name>` gets the class's remaining options:

- **`reset-header`, `reset-format`** – the API's own header saying when it starts again (`Headers.withReset`):
  `epoch-seconds`, `seconds-from-now` or `iso-8601`.
- **`pace-wait`** – the longest a call waits for a free slot under `pace` (`Pace.waitingAtMost`), e.g. `5s`.
- **`used-up-status`, `used-up-retry-after`** – which responses mean the API refused a call as used up (`usedUp`):
  the status (default 429) and how far away its `Retry-After` must be (default over 60s; `0s`: any).
- **`usage-url`, `usage-cost`** – the API's usage endpoint (`usage()`, `usageCost()`): Steward sends a GET to it,
  outside the guard, and reads what's left with the allowance's own headers.

A usage endpoint that needs an API key kept outside configuration (the family's apps keep keys in their database,
never in files) still needs a class: YAML has no way to add the key. The docs say so, and it's the only "class only"
case left.

Released as Steward 0.7.0 (freshness, on hold, moves to a later version).

## Out of Scope

- A usage endpoint that needs a POST, a body or a key from somewhere else (a class does that).
- Reading what's left from a usage endpoint's body (headers only, as the interceptor reads them).
- Changing the betting app: it keeps both its allowances as classes (The Odds API's usage check needs its key).

## Capabilities

### New Capabilities

(none)

### Modified Capabilities

- `api-allowance`: a new requirement, "Every option in configuration": an allowance in configuration has every option
  a class has, except a usage check that needs a key from outside configuration.

## Impact

- `AllowanceProperties` (six new fields), `ConfiguredAllowance` (reset header, pace wait, used-up rule, usage check
  over the JDK's `HttpClient`, so no new dependency), start-up errors for wrong values.
- Tests: `ConfiguredAllowancesTest` (each option, and the errors); the usage check against a local stand-in server
  (the JDK's `HttpServer`), never a real API.
- README: Options rows say what each is in `application.yaml`; "only a class can have" goes, except the key case;
  Usage Headers' own names show `reset-header`; changelog 0.7.0. The site is rebuilt.
