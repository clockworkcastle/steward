# Design

## Context

`Steward.now()` builds each allowance's warnings in `Watching`; a period rolls over in `Steward.current()`; refusals go
through `Steward.refuse()`. `Steward.java` is at 597 lines.

## Goals / Non-Goals

**Goals:** a usage level apps can draw, a forecast and a "keeps running out" warning with a number, all data. **Non-Goals:**
pacing, any UI, per-user history.

## Decisions

- **Room first:** move `answered` (the header reading, ~45 lines) into `Answers` (done; its state is package-private
  for it) (which already reads answers for
  the guards), `Steward` keeping a one-line public method; existing tests unchanged.
- **`Levels`** (new): `level(resource, each, bands)` = `times = limit / each` over the period's whole allowance (the
  person's per-user limit inside `as` on a limited pooled allowance); kind from `bands`; text "about N a day|month
  at X units each". `Level.Bands(long lowAtLeast, long mediumAtLeast)`, `of(...)` checks low ≥ medium.
- **Forecast:** period start = the reset less one period (a month back for MONTH); after a tenth of it, `rate =
  spent / elapsed`; `runsOutAt = now + left / rate` when that's before the reset. The warning's date is the day, in
  UTC ("around 24 Dec, 7 days before it resets"; within the day for daily allowances: "around 18:10").
- **`History`** (new): in memory per allowance, the period's refused units (added where a normal or essential call is
  refused for want of calls; optional work stops while calls are left, so it isn't counted) and
  the first time a normal-priority call was refused for want of calls; on rollover (`current`), `recordPeriod(api,
  starts, spent, refused, ranOutAt)`. `recentPeriods(api, 7)` for the warning; the advice is the average of spent +
  refused over the periods that ran out, rounded up to 100 (to 10 under 1,000), and "around" is their median run-out time
  of day. A restart mid-period loses that period's refused count (shown as at least what was spent).
- **Store:** `AllowanceStore.PeriodRow(Instant starts, long spent, long refused, Instant ranOutAt)`, default methods
  (none kept); `MemoryAllowanceStore` and `JdbcAllowanceStore` keep them; `steward_period` keeps the last 31 per API.

## Risks / Trade-offs

- A forecast from a few hours' spend is noisy: hence a tenth of the period first, and "not certain".
- Refused demand is a lower bound (work that wasn't tried isn't counted), so the advice can be low; the line says
  "what was asked for".
