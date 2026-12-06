# Design

## Context

Steward knows actions only when they're passed to it (`offer`, `run`, `plan`); it has no registry. Quartermaster's
`ActionBreakdown` (D24) found the action by name through its `Offers`. Steward's own breakdown carries the `Action`.

## Goals / Non-Goals

**Goals:** the breakdown's data and answer in Steward, usable from plain Java and on the Actuator endpoint.
**Non-Goals:** UI; What Fits per item; a registry of actions.

## Decisions

- **`public interface Breakdown { Action action(); List<Call> calls(); record Call(String label, String why, String
  group, boolean due, String notDueBecause) {} static Breakdown of(Action, Supplier<List<Call>>) }`**: the action itself, so Steward knows
  its API, priority and cost without a registry.
- **`default Answer answer(Steward)`** on `Breakdown`, not a `Steward` method: `Steward.java` is at 599 lines (the
  family's 600-line rule).
- **`Breakdown.Answer(String api, String action, Priority priority, String unit, int due, int total, String cost,
  List<Item> calls)`**, `Item(Integer order, String label, String why, String group, boolean due)`. `cost` from
  `Units`, the same words as an offer's line ("up to" for a ranged action).
- **Endpoint:** a second `@ReadOperation` with two `@Selector`s (`{api}/{action}`) on `StewardEndpoint`, which takes
  the `Breakdown` beans (an `ObjectProvider`, so none is fine). Two beans for one api/action → startup error.
- **Quartermaster follow-up:** its `/api/allowances/breakdown` calls `steward.breakdown(...)` for the app's Steward
  `Breakdown` beans and keeps its answer's shape (adding `unit` and `cost`), so pages don't change.

## Risks / Trade-offs

- A breakdown is only as good as the app's list; an app should run its work from the same list (the betting app does)
  and run each part as its action, so Steward's declared-vs-learnt check notices drift.
