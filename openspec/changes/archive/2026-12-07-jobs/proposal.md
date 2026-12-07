# Proposal

## Why

Today one piece of work goes to Steward as three loose arguments: `steward.estimate(LIVE_MATCH, refreshes, settings)`.
The second is a bare number next to an action that already has a cost, so "cost 2, number 60" reads as two costs. The
third is free text ("refresh 120 s") that has to be typed the same way every time, or the learnt costs split. And
repeated work makes the app do the sum itself (`2 * 60 * 60 / seconds`).

## What Changes

- **A job is an action plus how many times.** It's built from the action and passed as one value:
  - `FIXTURES.times(count)` – how many this time (5 competitions, 40 pages).
  - `LIVE_MATCH.every(Duration.ofSeconds(seconds)).over(Duration.ofHours(2))` – repeated work: Steward works out the
    count (60) and learns the cost separately for each frequency.
  - A setting that changes how many is the app's count (`times(count)`); one that changes what one costs is another
    action (as commentary on/off already is). Steward needs no settings argument.
  - An action on its own counts as once: `.add(DAILY_SYNC)`.
- **A plan is the one way to ask before doing work**, for one job or several:
  ```java
  steward.plan()
         .add(FIXTURES.times(5))
         .add(LIVE_MATCH.every(Duration.ofSeconds(120)).over(Duration.ofHours(2)))
         .afterTheReset(BACKFILL.times(40))
         .estimate();        // or .confirmation(): the choices to put to the user
  ```
  `steward.plan()` takes its allowance from the jobs (jobs on different allowances are refused). `.estimate()` replaces
  `total()`; `.confirmation()` replaces `offer()`, matching the docs page Confirmation.
- **How many more fit is part of the estimate:** `estimate.howMany()` (8: "about 81 calls · 707 remaining · fits 8
  times"), beside `cost()`, `remaining()` and `fits()`, the words Balance uses. When it doesn't fit, `fits()` is false,
  `howMany()` 0, and the text says why and until when. `steward.room(...)` and `Room` are deprecated; `Level.times()`
  becomes `Level.howMany()` (the old name deprecated).
- **Work itself takes a job:** `steward.run(job, work)`, `steward.level(job, bands)`.
- **Deprecated until 1.0, still working:** `steward.estimate(action, units, settings)`, `steward.offer(...)`,
  `room` (and `Room`), `run`/`level` with `(action, units,
  settings)`, `Level.times()`, `plan(resource)`, `Plan.add(action, units[, settings])`,
  `afterTheReset(action, units, settings)`, `total()` and `Plan.offer()`. Their settings string is stored as before.
- **Docs:** Actions gets a **Jobs** section, led by "the action is what one costs; the job is how many". Estimates becomes
  **Plans** (building a plan; its `estimate()`, with how many more fit); Confirmation stays its own page, starting from a plan. Every example uses `count` for how many (a comment says what's counted) and `seconds` for
  a frequency; blocks showing several actions use literals with comments. Examples stay general.
- **Quartermaster and the betting app** move to jobs and plans. The betting app's learnt costs start again once,
  because its stored settings text ("refresh 120 s") becomes the new key ("every 120 s").

## Capabilities

### New Capabilities
None.

### Modified Capabilities
- `api-allowance`: work is passed as jobs (times, every/over) and estimated or confirmed through a plan; the old
  forms are deprecated.

## Out of Scope

- A `with(...)`/`costing(...)` for settings (not needed: settings change the count or the action).
- Checking estimates against what runs really cost (`verify`; in `docs/ideas.md`).
- Renaming the `Offer` type (and Quartermaster's `OfferAnswer`), and `catchUp` → `refresh`.
- A job built from a bean or service instead of an action constant.
- Moving stored learnt costs across to the new keys (they start again; there are few).
