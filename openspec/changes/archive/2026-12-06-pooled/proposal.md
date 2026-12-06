# Proposal

## Why

Steward protects one allowance as if one person used it (each person runs the app with their own key). A hosted app
uses one paid key for everyone: the same planning, protecting and counting is needed, but also who used what, a
ceiling per person so one person can't use most of it, and work that has started keeping its credits. Nothing small
does this for an outbound budget (see `docs/ideas.md`, "Two ways an app uses a key"). This is the first stage; the
usage level and the owner's warnings are 0.6, pacing and fair share later.

## What Changes

- **Two modes per allowance: `INDIVIDUAL` (the default: as now) and `POOLED`** (one allowance everyone draws from),
  in `Allowance.mode()` and `steward.allowances.<name>.mode`. The mode is in each allowance's usage answer (`Now`).
- **Who each call is for: `Steward.as("user-42", work)`**, like `Steward.at(priority, work)`. Calls inside count
  towards the pool and that person. Work outside any `as` (scheduled fetches, data everyone reads) is the pool's only.
  In a Spring web app, an optional filter sets it from the signed-in user (`steward.pooled.user-from-principal`).
- **An optional per-user limit (pooled only): a ceiling, not a ration** (`Allowance.perUser()` /
  `per-user-limit` and `per-user-period`, e.g. 50 a day while the pool is monthly). Each person's spend is kept per
  period, in a new table.
- **Available to you:** inside `as`, everything that asks what's available (checks, offers, What Fits, estimates,
  room, breakdowns) uses the smaller of what's left of that person's limit and what the pool can give at the work's
  priority. A limit never gives out what the pool doesn't have. `steward.share(resource, user)` gives the person's
  share: limit, spent, left, reset and available to them.
- **Refusals say which ran out:** "Your share: 50 of 50 used today, resets 00:00" or the pool's usual line.
- **Reservations:** an action marked `.reserved()` holds its likely cost while it runs (a followed game), so other
  work can't take credits it's counting on; it spends from its hold, and what's left of it is released at the end.
  Works in both modes.
- Version 0.5.0.

## Out of scope (later)

- The usage level (Low / Medium / High) and the owner's warnings ("runs out on the 24th", "about 1,400 a day would
  cover you"): 0.6.
- Pacing through the period, fair share between active people, tiers, borrowing: later.
- How it's shown (Quartermaster's usage box: the Individual / Pooled badge, the pool's bar, "Yours"): its own change.

## Capabilities

### New Capabilities
(none)

### Modified Capabilities
- `api-allowance`: modes, who a call is for, per-user limits, available to you, reservations.

## Impact

- `Steward.java` is at 599 lines (the family's 600-line rule): the per-person counting and reservations go in new
  classes (`Shares`, `Holds`), and something moves out of `Steward` first to make room for the hooks.
- `AllowanceStore` gains per-user rows (default methods, so a custom store keeps compiling: memory-only for shares);
  `steward/schema.sql` adds `steward_share` (add-only, safe to run again). Quartermaster's migration adds it too.
- `Now` gains `mode` (0.x: a record change is allowed; note it in the changelog).
- Core stays Spring-free; the optional filter is Spring-only (`StewardBoundaryTest`).
- README: a "Pooled allowances" section (when it's worth it: "N a day each" alone is a table you can write yourself).
