## Why

Steward kept every renamed or replaced API working, marked deprecated, "until 1.0". Nothing uses them any more:
Quartermaster and the Sports Betting Assistant are on the current names (the last one, `Headers.left`, moved to
`Headers.remaining` on 15 Dec), and 0.12 isn't published, so no outside app depends on them either. Keeping them
costs a second name for many things in the code, the tests and the docs.

## What Changes

- **BREAKING** Remove every deprecated member and class:
  - `StewardGuard` (the 0.1 interceptor name) → `AllowanceInterceptor`
  - `AllowanceRepository` → `JdbcAllowanceStore`
  - `Breakdown` → `Calls` (and the Actuator endpoint no longer reads `Breakdown` beans)
  - the "left" names: `Steward.Now` and `now(resource)` → `Balance` and `balance(resource)`; every `left()` →
    `remaining()`; `Headers.left(...)` and `left()` → `Headers.remaining(...)`; the yaml key `left-header` →
    `remaining-header`; the gauge `steward.left` → `steward.remaining`
  - the old forms with `(action, units, settings)`: `estimate`, `offer`, `room` and `Room`, `run`, `level` → a job
    (`times(n)`, `every(…).over(…)`) or a plan; `Level.times()` → `howMany()`; `plan(resource)` → `plan()`;
    `Plan.add(action, units[, settings])` and `afterTheReset(action, units, settings)` → a job; `total()` and
    `Plan.offer()` → `estimate()` and `confirmation()`; `Action.cost()` → its estimated cost
  - `Steward.spend(...)` (three forms) → `steward.call(resource)` (`.cost`, `.importance`, `.costAtMost`, `.run`)
- Tests that used them move to the current forms, with the same numbers.
- The spec drops "until 1.0" from every requirement; the CHANGELOG lists each removal and its replacement.

## Out of scope

- Any behaviour change: everything removed has a replacement that gives the same result.
- Quartermaster and the betting app: they use none of these (checked 15 Dec).
- The version number: still 0.12.0, which isn't published.

## Capabilities

- api-allowance: the "until 1.0" requirements go; Balance and Breakdowns lose their old names.
