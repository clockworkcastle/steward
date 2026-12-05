## ADDED Requirements

### Requirement: When to ask before spending
Before work that costs, Steward SHALL say whether to ask the person first, and why: when the work doesn't fit at its
priority, when it would cross a priority's line, or when it costs more than the allowance's ask-above share of what's
left (10% unless declared). Otherwise it SHALL say not to ask.

Checked by: `OfferTest`

#### Scenario: Small work just runs
- **WHEN** 902 calls are left for normal work and fetching 5 competitions' fixtures costs 5 calls
- **THEN** it doesn't ask, and the one choice is "5 calls · 902 left"

#### Scenario: Big work asks
- **WHEN** 902 calls are left and following a match is learnt to cost about 132 calls
- **THEN** it asks, saying "about 132 calls is 15% of the 902 left"

#### Scenario: Always ask
- **WHEN** the allowance's ask-above share is 0 and fetching fixtures costs 5 calls
- **THEN** it asks

### Requirement: The choices offered
An offer SHALL list the person's choices, each with its cost and whether it fits: all of it (only when it fits),
what fits (an "up to" or step-by-step action's most units that fit), only the important parts (a plan without its
optional work, when that fits) and not now (with when the limit starts again).

Checked by: `OfferTest`

#### Scenario: All of it, or not now
- **WHEN** 902 calls are left and following a match is learnt to cost about 132 calls
- **THEN** the choices are "about 132 calls · 902 left" and "Not now: starts again at 00:00 UTC"

#### Scenario: What fits
- **WHEN** 320 calls are left, optional work stops at 300, and last season's results are up to 40 pages at 1 call each
- **THEN** it asks, saying "up to 40 calls needed, 20 left for optional work", the choices are "20 of the 40 · 20 calls" and
  "Not now: starts again at 00:00 UTC", and all 40 isn't offered

#### Scenario: Only the important parts
- **WHEN** 320 calls are left and a plan has fixtures (5 calls), following a match (about 132) and last season's results (40, optional)
- **THEN** the choices are "Only the important parts: 137 calls" (fixtures and the match) and "Not now"

### Requirement: Nothing held by an offer
An offer SHALL hold nothing aside: the chosen work SHALL be checked again when it runs.

Checked by: `OfferTest`

#### Scenario: A stale offer
- **WHEN** an offer said 132 calls fit, then other work spent all but 100, and the person chooses all of it
- **THEN** the run is refused before anything is sent: "132 calls needed, 100 left"
