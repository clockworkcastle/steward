# Proposal

## Why

Today one piece of work goes to Steward as three loose arguments: `steward.estimate(LIVE_MATCH, refreshes, settings)`.
The second is a bare number next to an action that already has a cost, so "cost 2, number 60" reads as two costs. The
third is free text ("refresh 120 s") that has to be typed the same way every time, or the learnt costs split. And
repeated work makes the app do the sum itself (`2 * 60 * 60 / seconds`).

## What Changes

- **A job is an action plus how many times.** It's built from the action and passed as one value:
  - `LIVE_MATCH.times(count)` – how many this time (5 competitions, 40 pages).
  - `LIVE_MATCH.every(Duration.ofSeconds(seconds)).over(Duration.ofHours(2))` – repeated work: Steward works out the
    count (60) and learns the cost separately for each frequency.
  - A setting that changes how many is the app's count (`times(count)`); one that changes what one costs is another
    action (as commentary on/off already is). Steward needs no settings argument.
- **Every place that took `(action, units, settings)` takes a job:** `estimate`, `room`, `offer`, `run`, `level`,
  `plan(...).add(...)`. An action on its own counts as once: `steward.estimate(DAILY_SYNC)`.
- **A plan reads like one job:** `steward.plan("scores-api").add(FIXTURES.times(5)).add(...).estimate()`, as
  `steward.estimate(job)` is for one, and `.offer()` as `steward.offer(job)`. `afterTheReset(job)` takes a job too.
  `total()` stays, deprecated, until 1.0.
- **The old forms keep working until 1.0, marked deprecated:** `estimate(action, units, settings)` and the rest, and
  `Plan.add(action, units[, settings])`. Their settings string is stored as before.
- **Docs:** Actions gets a **Jobs** section, led by "the action is what one costs; the job is how many". Every example
  uses `count` for how many (a comment says what's counted) and `seconds` for a frequency; blocks showing several
  actions use literals with comments. Examples stay general, nothing from one app.
- **Quartermaster and the betting app** move to jobs. The betting app's learnt costs start again once, because its
  stored settings text ("refresh 120 s") becomes the new key ("every 120 s").

## Capabilities

### New Capabilities
None.

### Modified Capabilities
- `api-allowance`: actions are passed as jobs (times, every/over); the old forms are deprecated.

## Out of Scope

- A `with(...)`/`costing(...)` for settings (not needed: settings change the count or the action).
- Checking estimates against what runs really cost (`verify`; in `docs/ideas.md`).
- Renaming `offer` → `confirmation` and `catchUp` → `refresh`.
- A job built from a bean or service instead of an action constant.
- Moving stored learnt costs across to the new keys (they start again; there are few).
