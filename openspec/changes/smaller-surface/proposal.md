## Why

After `simpler-api` there are still two small overlaps in how work runs, and a public surface larger than apps need.
`steward.run(action, settings, work)` repeats `steward.run(action.times(1, settings), work)`; a one-off call takes
`.importance(...)` while everything else now says priority (`@Priority`). Of Steward's 54 public types, the apps use
35: several of the rest are Spring wiring an app never names (the web controller, the `@Spends` post-processor, the
refusal advice, the metrics binder, the user filter, the Actuator endpoint), and `Job` has a public constructor that
takes an `ActionInfo`, which apps can't make. 0.13.0 isn't released, so these go in it.

## What Changes

- **BREAKING One `run`.** `steward.run(work, fn)` (and `run(action, fn)`, once) is the way to run work;
  `run(action, settings, fn)` goes (`steward.run(action.times(1, settings), fn)` instead).
- **Kept: `steward.call(resource)`** for a call that is no action (an SDK call), with its cost known before or only from
  the response (`cost`, `costAtMost`, `run(call, costFrom)`): nothing else does that. **BREAKING** its
  `.importance(p)` becomes `.priority(p)`.
- **BREAKING Spring wiring no longer public** where Spring doesn't need it: `StewardWebController`,
  `SpendsPostProcessor`, `RefusedAdvice`, `StewardMetrics`, `StewardUserFilter`, `StewardActuatorEndpoint`. Each is
  made package-private only if Steward's Spring tests still pass; one that must stay public stays, noted in the design.
  `StewardAutoConfiguration` and `AllowanceProperties` stay public (an app can exclude the one and bind the other).
- **BREAKING `Job`'s constructor is package-private**: jobs come from `action.times(...)` and `every(...).over(...)`.
- `public-api.txt` shrinks accordingly.

## Capabilities

### New Capabilities

(none)

### Modified Capabilities

- `api-allowance`: a one-off call's priority is `.priority(p)`; running an action with settings is a job (`times(1, settings)`).

## Impact

- Steward: `Steward` (one `run` overload fewer), `CallBuilder`, the six Spring classes' visibility, `Job`, tests,
  README, CHANGELOG 0.13.0, `public-api.txt`.
- Apps: none expected (neither calls `run(action, settings, fn)`, `.importance(...)`, nor names those classes);
  checked by their builds.

## Out of scope

- Merging `call(resource)` into `run`: kept, as the one way to spend on a call that isn't an action.
- The docs rework (pick-your-path page, glossary): next, after this.
