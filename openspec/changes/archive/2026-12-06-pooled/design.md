# Design

## Context

`Steward` holds one count per allowance (`AllowanceStore.Row`) and checks every guarded call in `check` → `available`.
Priority travels with the work as a `ScopedValue` (`Steward.at`); a run's spend is gathered the same way (`RUN`).
`Steward.java` is at 599 lines.

## Goals / Non-Goals

**Goals:** pooled allowances with per-user ceilings, "available to you" everywhere Steward answers, and reservations,
without changing anything for individual allowances. **Non-Goals:** fair share, tiers, borrowing, pacing, the usage
level and owner warnings (later), any UI.

## Decisions

- **Make room first:** move the read-only answers (`estimate`, `room`, `affordable`, `usage`) into `Estimates`, and
  "the API refused as used up" into `Rechecks`, which `Steward` delegates to. Behaviour unchanged (existing tests).
- **`Allowance.Mode { INDIVIDUAL, POOLED }`**, `default Mode mode()`; **`record PerUser(long limit, Period period)`**,
  `default PerUser perUser()` (null: none); `AllowanceProperties` gains `mode`, `perUserLimit`, `perUserPeriod`.
  A per-user limit on an individual allowance is a startup error.
- **`Steward.as(String user, Supplier<T>)`** binds a `ScopedValue<String> USER`; `Steward.user()` reads it.
  Spring-only `StewardUserFilter` (a `OncePerRequestFilter`, off unless `steward.pooled.user-from-principal: true`)
  wraps the request in `as(principal name)`.
- **`Shares`** (new class): per-user rows `(api, who, resets_at, spent)` through `AllowanceStore`'s new default
  methods `readShare` / `writeShare` (default: kept in memory, so custom stores still compile);
  `JdbcAllowanceStore` and `steward/schema.sql` add `steward_share`. Its period follows `PerUser.period`, reset on the
  same clock as the allowance.
- **Hooks in `Steward`:** `available(resource, priority)` = pool's available − others' holds, then, if `USER` is bound
  and the allowance has a per-user limit, `min(that, share left)`. Spending (`spent`, `answered`) adds the cost to the
  user's share when `USER` is bound. Because offers, plans, What Fits, estimates, room and breakdowns all go through
  `available`, they become per user with no changes of their own. Refusals name the share when it's the share that
  ran out.
- **`steward.share(resource, user)`** → `Share(String user, long limit, long spent, long left, Instant
  resetsAt, long available)`; `Now` gains `Mode mode`.
- **`Holds`** (new class): `Action.reserved()` sets `holds`; `run` registers a hold of `likely(action, units,
  settings)` (or the declared cost before 3 runs); the run's own spend comes off its hold first; other work's
  `available` subtracts every other run's remaining hold; the hold is released in `finally`. Reservations are in
  memory (a restart ends the runs anyway).
- **Endpoint:** `/actuator/steward` shows the mode; per-user answers aren't on it (people's names stay out of an
  operational endpoint).

## Risks / Trade-offs

- **Holds and the API's own count:** the API's headers still set the pool; holds are Steward's own bookkeeping on
  top, so a hold can't make the pool look bigger than the API says.
- **A user id in the database:** `steward_share.who` holds whatever the app passes; the README says to pass an id,
  not personal data, and the table is cleared each period.
- **Concurrency:** a person's share is checked and counted as the pool is (check, call, record): calls already in
  flight can take a share a little over its ceiling, as they can the pool today.
