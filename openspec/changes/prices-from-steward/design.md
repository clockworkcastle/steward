# Design

## Context

`Calls.answer` sums `action().estimatedCost().total(due)`. `EndpointCalls` knows each call's cost (`endpoints.cost(e,
args)`), but the answer drops it. Action classes are priced through `Actions.confirmation`, which also gives choices
and the balance: heavy for a label next to a toggle. `TypedActions.build` already turns text fields into an instance.

## Goals / Non-Goals

**Goals:** a page can show every cost without knowing a price; a list's total is right when its calls differ.

**Non-Goals:** pricing hypothetical settings the server doesn't have (the page passes the values it shows); badges.

## Decisions

- **`Calls.Call` gets an optional `Long cost`** (a 6-argument constructor; the 5-argument one keeps null = the action's
  cost per unit). `EndpointCalls` fills it per call. `Item` gets `long cost`. The total is the sum over due calls; with
  no own costs it equals today's `estimatedCost().total(due)`, so existing answers don't change.
- **`Price(long cost, String unit, String text)`** from `Actions.price(name, units, fields)`: an action class is built
  from its fields (`TypedActions.build`), its `cost()` times `units` (default 1); a declared action is its
  `estimatedCost().total(units)`. Text as everywhere: number first, "up to" for `@UpTo`.
- **Web:** `GET {base}/actions/{action}/price` with `units` and the class's fields as query parameters, like
  `/confirmation`. Errors as the rest: an unknown action 400, a missing field 400 naming it.

## Risks / Trade-offs

- Learnt costs aren't used for a price from fields: they're kept per settings key, not per field values. Fine for
  labels ("what a refresh costs as declared"); confirmations still use what's learnt.
