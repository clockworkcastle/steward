# Proposal: Ask before spending (Steward 0.3)

## Why

Apps with a person in front of them want to confirm before work spends a lot of a usage limit ("this will cost about
132 calls of the 902 left: go ahead?"), and to offer something smaller when the whole job won't fit. Today each app
writes that itself from `estimate`, `room` and `plan`; when to ask and what to offer are the same in every app, so
they belong in Steward. Drawing the question stays the app's (or Quartermaster's) job.

## What Changes

- **An offer before work that costs.** For an action (or a plan of several), Steward says whether to ask the person
  first, why, and the choices, each with its cost and whether it fits:
  - **All of it**, when it fits at its priority.
  - **What fits**, for an "up to" or step-by-step action: the most units that fit now.
  - **Only the important parts**, for a plan: its essential and normal work, without the optional.
  - **Not now**, with when the limit starts again.
- **When to ask, per allowance:** when the work doesn't fit, when it would cross a priority's line (dip into the
  reserve, or below where optional work stops), or when it costs more than a share of what's left (10% by default;
  0 asks every time, as the betting app's rule needs). In code or in `application.yaml` (`ask-above`). Small work
  just runs.
- **Nothing is held.** Whatever the person picks is checked again when it runs, so an offer that went stale can't
  overspend.
- README: "Show the cost before spending" becomes "Ask before spending", with the two-request pattern for a web
  app (the offer, then the chosen run). Version 0.3.0.

Out of scope: drawing the question (Quartermaster's shared pop-up is a follow-on change; the betting app keeps its
own until then); holding calls aside between the offer and the click; queueing work for later (job queues and
schedulers do that; `affordable` and `useItOrLoseIt` already tell a scheduled job when to go).

## Capabilities

### New Capabilities

None.

### Modified Capabilities

- `api-allowance`: offers before spending (when to ask, why, and the choices).

## Impact

Steward only: a new `Offers` (Steward is at its 600-line limit), `Steward.offer(...)`, `Plan.offer()`,
`Allowance.askAbove()` and its `ask-above` setting. No new dependencies; works without Spring like the rest of the
core. Nothing changes for apps that don't call it.
