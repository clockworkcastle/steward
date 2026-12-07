# Proposal

## Why

A breakdown already lists the calls a piece of work would make and which are due, so Steward knows how many. But a
plan only takes actions and jobs, so an app with a breakdown has to count its due calls and write `SQUADS.times(2)`
itself, repeating what Steward knows. And the app's settings page needs the other count too: what each part costs from
fresh, every call as if nothing were saved.

## What Changes

- **A breakdown can be added to a plan, confirmed or run**, like an action or a job: `steward.plan().add(squads)`.
  Its count is its due calls.
- **`breakdown.all()`** is the same breakdown counting every call, due or not (what it costs from fresh):
  `steward.plan().add(squads.all()).estimate()`.
- `times(count)` and `every(...).over(...)` stay, for work whose calls aren't listed. The docs lead with breakdowns
  where there is one: the exact calls, then just how many, then how often for how long.
- **The betting app's settings page** adds its declared breakdowns to plans (`all()` for the settings page's costs),
  instead of working out each part's count first, where its parts are breakdowns.

## Capabilities

### New Capabilities
None.

### Modified Capabilities
- `api-allowance`: a breakdown is work a plan takes (its due calls, or all of them).

## Out of Scope

- Learning the cost of one (`docs/ideas.md`).
- Removing `times(count)`.
- Grouping a breakdown's calls into a plan's What Fits by group (it already cuts them in order).
