# Proposal

## Why

A breakdown already lists the calls a piece of work will make and which are due, so Steward knows how many. But a
plan only takes actions and jobs, so an app with the list has to count its due calls and write `FIXTURES.times(2)`
itself, repeating what Steward knows. A settings page also needs the other count: what the work costs from fresh,
every call as if nothing were saved. And "breakdown" names how the list is shown, not what it is: an action's calls.

## What Changes

- **`Breakdown` becomes `Calls`:** one action and the calls it will make this time, each due or not, built by the app
  from its own data and settings each time it's asked: `Calls.of(FIXTURES, () -> ...)`. `Breakdown` keeps working,
  deprecated, until 1.0.
- **Calls can be added to a plan, confirmed or run**, like an action or a job: `steward.plan().add(fixtures)`. Steward
  counts them; no `times(...)`.
- **`plan.all()`** counts every listed call, due or not (what the work costs from fresh); without it, a plan counts the
  due ones (what running it now costs). Jobs from `times` and `every`/`over` count the same either way:
  ```java
  steward.plan().add(fixtures).estimate();          // the due calls: "2 calls · 902 remaining · fits 451 times"
  steward.plan().add(fixtures).all().estimate();    // all of them:   "3 calls · 902 remaining · fits 300 times"
  ```
- **Three ways to say how many**, in the docs in this order: the exact calls (`Calls`), just how many
  (`times(count)`), how often for how long (`every(...).over(...)`).
- **Docs:** What Work Calls becomes **Calls**, and shows calls in a plan with `all()`.
- **Apps** move a settings page's costs onto plans of their declared calls (`all()`), where a part has a list.

## Capabilities

### New Capabilities
None.

### Modified Capabilities
- `api-allowance`: calls are work a plan takes (due ones, or all with `plan.all()`); `Breakdown` is renamed `Calls`.

## Out of Scope

- Learning the cost of one (`docs/ideas.md`).
- Removing `times(count)`.
- Renaming Quartermaster's breakdown pop-up and endpoint (`/api/allowances/breakdown`); Actuator's
  `/actuator/steward/{api}/{action}` keeps its shape.
