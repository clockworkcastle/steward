# Design

## Context

`Breakdown` is a public interface (`action()`, `calls()`), made with `Breakdown.of(action, supplier)` or as a Spring
bean, answered with `answer(steward)`. `Work` is sealed: `Action` and `Job`. `Plan.add`, `afterTheReset`, `run` and
`level` take `Work`.

## Goals / Non-Goals

**Goals:** a breakdown is work, counted by its due calls, or all of them; nothing else changes.

**Non-Goals:** changing what a breakdown's answer says, or how What Fits cuts.

## Decisions

- **`Breakdown extends Work`** and `Work` permits it; `Breakdown` becomes `non-sealed`, so apps keep implementing it.
  Its `job()` is `action().times(due calls)`; its learnt-cost key is empty, as for `times`.
- **`all()`** returns a breakdown of the same action whose calls are all due (their labels and groups kept), so its
  answer, plans and runs count every call. Its `answer()` lists them all as due.
- **The calls are read once per `add`**, when the job is made, so a plan's estimate and its confirmation count the same
  calls even if the app's data changes in between.
- **The app** moves the settings page's server side (`/stats/estimate`'s fresh parts) onto `breakdown.all()` where a
  part has a breakdown; parts without one keep `times(count)`.

## Risks / Trade-offs

- A breakdown that lists calls slowly (it reads the app's data) is now read on each `add` as well as each answer →
  documented: `calls()` should read what's saved, never call the API (as today).
