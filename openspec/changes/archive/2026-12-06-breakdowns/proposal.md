# Proposal

## Why

An app shows what a piece of work costs ("42 calls per squads refresh"), but the person can't see which calls make up
that number, which are due now, or how important they are. Only the app knows its calls, but the answer (priority, the
order What Fits cuts them in, how many are due) is the same for every app. Quartermaster has it now (its
`ActionBreakdown`); it belongs in Steward, so any app using Steward gets it, with or without that template.

## What Changes

- **`Breakdown`**: an app's list of the calls one declared `Action` would make, in the order the work makes them
  (What Fits' order), each with a label, what it's for, an optional group and whether it's due now. A plain interface
  (or `Breakdown.of(action, supplier)`), declared as a Spring bean or passed in by hand.
- **`breakdown.answer(steward)`** (on `Breakdown`: `Steward.java` is at its 600-line limit) answers `Breakdown.Answer`: the API, the action's name and priority, the unit
  ("calls", "credits"), how many are due of how many, and each call with its place among the due ones (1, 2, ...;
  none when not due), plus a cost line for the due ones ("2 calls", "up to 3 calls" for a ranged action). No calls.
- **Endpoint:** `GET /actuator/steward/{api}/{action}` answers the breakdown of a declared `Breakdown` bean (404
  when there's none). Read-only, served only when the app exposes the `steward` endpoint, like the rest of it.
- **No UI.** Steward gives data only; drawing it (a pop-up, a link in a usage box) is the app's or its template's.
- What Fits stays a count ("squads 48 of the 75"): Steward doesn't take a plan's items (decided 6 Dec 2026).
- Version 0.4.0.

## Out of scope

- What Fits naming the exact items it keeps (an itemised plan).
- Calls made outside any declared action (ideas backlog).
- Quartermaster's switch to this (its own change: `/api/allowances/breakdown` passes Steward's answer through, and
  its `ActionBreakdown` goes) and the betting app's Odds API breakdowns.

## Capabilities

### New Capabilities
(none)

### Modified Capabilities
- `api-allowance`: breakdowns of an action's calls, in Java and on the endpoint.

## Impact

- New `Breakdown.java` (with `answer(steward)`); `StewardEndpoint` gains the two-selector read and takes the
  `Breakdown` beans (`StewardAutoConfiguration`). No new dependencies, nothing on the plain-Java path needs Spring.
- README section, spec, `docs` changelog, pom 0.4.0, tag `v0.4.0`.
