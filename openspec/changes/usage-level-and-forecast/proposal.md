# Proposal

## Why

Apps judge "Low / Medium / High usage" themselves (the betting app's `usageLevel`: how many followed matches the
allowance covers at these settings, against its own lines), and nobody tells the owner that an allowance is heading
for empty, or keeps running out, until calls start failing. Steward has the numbers for both. This is 0.6, the stage
after pooled allowances (see `docs/ideas.md`).

## What Changes

- **Usage level:** `steward.level(resource, eachRun, bands)` (and `level(action, units, settings, bands)`, using the
  run's likely cost) answers `Level(kind, times, each, text)`: `LOW`, `MEDIUM` or `HIGH`, how many runs a period's
  allowance covers, and a line: "about 21 a month at 23 credits each". `bands` are the app's lines in runs per period
  (`Level.Bands.of(60, 25)`: 60 or more is low, 25 or more medium, fewer high). A run that costs nothing is LOW. Data
  only: the words and colours stay the app's. Inside `Steward.as` on a pooled allowance with a per-user limit, it's
  the person's limit that's covered.
- **Runs out early (a warning):** when at least a tenth of the period has gone and, at the rate spent so far, what's
  left would run out before the reset, `now(resource).warnings()` says so: "At this rate it runs out around 24 Dec, 7
  days before it resets." Not certain (a forecast). `steward.forecast(resource)` gives the numbers (`Forecast(runsOutAt,
  projected, limit)`; `runsOutAt` null when it lasts).
- **Keeps running out (a warning with a number):** at the end of each period Steward records what was spent, what was
  refused (asked for but not allowed) and when it first ran out, in a new table. When it ran out in 3 or more of the
  last 7 periods: "Ran out on 4 of the last 7 days (around 18:10): about 1,400 calls a day would cover what was asked
  for." The number is the average of spent plus refused in those periods, rounded up to a hundred.
- Version 0.6.0.

## Out of scope (later)

- Pacing through the period, fair share, tiers, borrowing.
- Quartermaster drawing the level and the warnings (its own change: "the usage box draws what Steward answers"); the
  betting app's `usageLevel` goes then.

## Capabilities

### New Capabilities
(none)

### Modified Capabilities
- `api-allowance`: usage level, a runs-out-early forecast, and the keeps-running-out warning.

## Impact

- New classes `Levels` (level and forecast) and `History` (periods' records); `Steward.java` (597 lines) only
  delegates, so some more of it moves out first.
- `AllowanceStore` gains `recordPeriod` / `recentPeriods` (default: none, so custom stores still compile); new table
  `steward_period` (add-only); Quartermaster's migration adds it and keeps it on Clear Data.
- README sections "Usage level" and "Warnings" (the two new ones), CHANGELOG 0.6.0.
