# Design: Ask before spending

## Context

`estimate` (an action's cost against what's left at its priority, learnt costs as "about"), `room` (how many more
fit) and `Plan.total()` (several actions added up, optional work counted against its own line) already have the
numbers; nothing says when a person should be asked or what smaller job to offer. `Steward` is at 597 lines
(`ClassSizeTest` keeps every class under 600), so new logic goes in its own class, as `Learnt` and `Watching` did.

## Goals / Non-Goals

**Goals:** one call that answers "ask the person? why? what can they choose?" the same way in every app; choices
built only from what Steward already knows; nothing held or reserved.

**Non-Goals:** any UI; reserving calls between the offer and the run; queueing or scheduling refused work.

## Decisions

**`Steward.offer(action, units, settings)` and `Plan.offer()` return an `Offer`:**
`record Offer(boolean ask, String why, List<Choice> choices)` and
`record Choice(Kind kind, long units, long cost, boolean fits, String text)`, `Kind` being `ALL`, `WHAT_FITS`,
`IMPORTANT_ONLY`, `NOT_NOW`. A plan's choices also carry the plan's items they keep (`items()`), so the app runs
exactly those. The work is done in a package-private `Offers`, under Steward's lock for one consistent view, after the
usual re-check when the API's number is old (it's a decision).

**When to ask** (the first that applies is the `why`):
1. it doesn't fit at its priority: "132 calls needed, 120 left";
2. it would cross a line: it fits only by spending the reserve (essential work), or leaves less than where optional
   work stops: "would leave 260, below the 300 optional work stops at";
3. it costs more than `askAbove()` of what's left at its priority (`Allowance.askAbove()`, a new default, 0.1):
   "about 132 calls is 15% of the 902 left". `askAbove() == 0` asks every time; 1 asks only for 1 and 2.
Otherwise `ask` is false, `why` is null, and the one choice is `ALL`.
*Instead of:* a fixed rule (apps differ: the betting app shows every vendor cost) or asking whenever the cost is
estimated (asks too often for 5-call jobs).

**Choices.** `ALL` only when it fits. `WHAT_FITS` only for an "up to" or step-by-step action, when some but not all
units fit: the most units whose cost fits (by the declared cost per unit, or the learnt one). `IMPORTANT_ONLY` only
for a plan with optional items, when the rest fits. `NOT_NOW` always, with the reset: "Not now: starts again at
00:00 UTC". Texts are number-first like `estimate`'s; "what fits" says "20 of the 40 · 20 calls" (Steward doesn't know the app's word
for a unit; the app has `units()` for its own).

**Nothing reserved.** An offer is a snapshot; the chosen run goes through `run`/`check` as any other and can still be
refused, with its reason. *Instead of:* a token that holds the calls (holds them for someone who may never click;
already out of scope in 0.2).

**`ask-above` in `application.yaml`** beside the other options (`steward.allowances.<name>.ask-above: 0`).

## Risks / Trade-offs

- [The learnt cost is an estimate, so "what fits" can be a little off] → the run is checked again; a step-by-step
  action stops cleanly if it runs short.
- [More API surface] → three small records and two methods; `estimate` and `room` stay as they are.

## Migration Plan

Release 0.3.0 after 0.2.0. The betting app can then replace its own cost check with `offer(...)` and
`askAbove() == 0`; Quartermaster's pop-up follows as its own change.
