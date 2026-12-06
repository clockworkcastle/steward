# Changelog

## 0.6.0 (6 December 2026)

- **Usage level:** `steward.level(resource, each, Level.Bands.of(low, medium))` (or for an action at its likely cost):
  `LOW`, `MEDIUM` or `HIGH`, how many runs a period covers, and a line ("about 21 a month at 23 credits each").
- **Forecast:** `steward.forecast(resource)`, and a warning once a tenth of the period has gone and it's heading for
  empty: "At this rate it runs out around 24 Dec, 7 days before it resets."
- **Keeps running out:** each period is recorded as it ends (new table `steward_period`); when it ran out in 3 or more
  of the last 7, a warning says how often, about when, and how much a period would cover what was asked for.
- `AllowanceStore` gains `recordPeriod` / `recentPeriods` (default: not kept).

## 0.5.0 (6 December 2026)

- **Pooled allowances:** `Allowance.mode()` (`INDIVIDUAL`, the default, or `POOLED`), an optional per-user limit
  (`perUser()`, or `mode`, `per-user-limit`, `per-user-period` in config), `Steward.as(user, work)`, and
  `steward.share(resource, user)` (spent, left, and what's available to them: never more than the pool can give).
  Refusals say whether their share or the pool ran out. Spring web apps can run each request as its signed-in user
  (`steward.pooled.user-from-principal`). New table `steward_share`.
- **Reservations:** `Action.reserved()`: a run holds its likely cost while it runs; other work can't spend it.
- **Changed:** `Steward.Now` has a new last component, `mode`; `Action` has a new last component, `holds`;
  `AllowanceProperties` has `mode`, `perUserLimit`, `perUserPeriod`. Code that builds these records itself needs the
  new values (0.x: the API may still change before 1.0.0).

## 0.4.0 (6 December 2026)

- **What work calls (`Breakdown`):** an app lists the calls one declared action would make, each due or not (and why
  not); `breakdown.answer(steward)` gives the action's priority, the unit, how many are due, their order and the due
  ones' cost. No calls, nothing held. Spring apps' `Breakdown` beans are on `/actuator/steward/{resource}/{action}`.

## 0.1.0 (4 December 2026)

The first release. Steward manages an app's limited resources and priorities: API calls, database reads, AI tokens
and more.

- **Allowances:** a limit, a period (a day or a month), a reserve; kept in the app's database or in memory.
- **Guards:** `StewardGuard` on Spring's `RestClient` or `RestTemplate` (reads the API's own numbers from its
  headers), `@Spends` on any bean's method, or `spend` by hand.
- **Priorities:** `ESSENTIAL`, `NORMAL`, `OPTIONAL`. Running low, optional work stops first.
- **Actions and plans:** named costs ("up to 40 calls"), runs that learn what they really cost per setting, plans
  added up before they run, and how many more fit (`room`).
- **What counts:** free errors or empty answers (`Charges`), or a cost worked out from the answer.
- **Speed limits:** `Pace.perMinute(10)`: waits for a free slot, or refuses.
- **Caches:** `affordable(...)`, with "use it or lose it" near the reset.
- **Warnings:** when Steward's numbers and the API's disagree, saying how sure it is.
- **Metrics and an endpoint:** Micrometer meters per API, and `/actuator/steward`.

Settings: `steward.store` (database, memory or auto), `steward.create-tables`, `steward.catch-up-on-start`.

0.x: the API may still change before 1.0.0.
