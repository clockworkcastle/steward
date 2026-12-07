# Design

## Context

`Breakdown` is a public interface (`action()`, `calls()`, `answer(steward)`, nested `Call`, `Answer`, `Item`), made with
`Breakdown.of(action, supplier)` or declared as a Spring bean (the Actuator endpoint finds them). `Work` is sealed:
`Action` and `Job`. `Plan` adds each item's cost as it's added.

## Goals / Non-Goals

**Goals:** a list of calls is work; a plan counts due calls, or all with `all()`; the name says what it is.

**Non-Goals:** changing a list's answer, or how What Fits cuts.

## Decisions

- **`Calls` is the new public interface** (non-sealed, extends `Work`) with what `Breakdown` has: `action()`,
  `calls()`, `answer(steward)`, `Calls.of(...)`, and the nested `Call`, `Answer`, `Item`. `Breakdown` becomes a
  deprecated interface extending `Calls` (its nested types kept as deprecated aliases where Java allows; otherwise
  apps change `Breakdown.Call` to `Calls.Call`, noted in the changelog). Spring beans of either type are found.
- **`job()`** of a list is `action().times(due calls)`, key empty, as for `times`.
- **A plan keeps what it was given** (each added work, and for a list its due and total counts, read once when added),
  and adds up when it's read, so `all()` can come anywhere before `estimate()` or `confirmation()`. A list's calls are
  read once per `add`, so an estimate and a confirmation of the same plan count the same calls.
- **`all()`** switches the whole plan; for a job it changes nothing. What Fits for a list cuts its calls in order, as
  today.
- **`run(calls, work)`** runs the due calls' count (a run is what's due now).

## Risks / Trade-offs

- Renaming a public interface touches every app that declares breakdowns → `Breakdown` stays, deprecated, until 1.0.
- A list built slowly (from the app's data) is now read on each `add` as well as each answer → documented: build it
  from what's saved, never call the API (as today).
