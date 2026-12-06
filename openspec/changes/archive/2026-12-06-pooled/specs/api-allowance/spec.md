## ADDED Requirements

### Requirement: Individual or pooled
An allowance SHALL be `INDIVIDUAL` (the default, as before) or `POOLED`, from `Allowance.mode()` or
`steward.allowances.<name>.mode`, and its usage answer SHALL say which.

Checked by: `PooledTest`

#### Scenario: Default
- **WHEN** an allowance declares no mode
- **THEN** it's INDIVIDUAL and Steward behaves as in 0.4

#### Scenario: Pooled in config
- **WHEN** `steward.allowances.goal-api.mode: pooled`
- **THEN** `now("goal-api").mode()` is POOLED

### Requirement: Who a call is for
Inside `Steward.as(user, work)`, every guarded call SHALL count towards the pool and towards that user; outside any
`as`, a call SHALL count towards the pool only.

Checked by: `PooledTest`

#### Scenario: Shared work
- **WHEN** a scheduled refresh spends 60 calls outside any `as`, then Anna spends 5 inside `as("anna")`
- **THEN** the pool has spent 65 and Anna 5

### Requirement: Per-user limit
A pooled allowance MAY have a per-user limit with its own period. Inside `as(user)`, what's available SHALL be the
smaller of what's left of the user's limit and what the pool can give at the work's priority; a refusal SHALL say
whether the user's share or the pool ran out.

Checked by: `PooledTest`

#### Scenario: The share runs out
- **WHEN** Ben has a limit of 50 a day, has spent 50, and the pool has 60,000 left
- **THEN** his next call is refused: "Your share: 50 of 50 calls used today, resets 00:00 UTC"

#### Scenario: The pool runs out first
- **WHEN** Anna has 10 left of her 50 and the pool can give 6
- **THEN** 6 is available to her, and an offer for 10 offers What Fits for 6

### Requirement: Reservations
An action marked `.reserved()` SHALL hold its likely cost while it runs; other work SHALL NOT be able to spend what's
held, the run SHALL spend from its hold, and what's left of it SHALL be released when the run ends.

Checked by: `HoldsTest`

#### Scenario: Two games, credits for one
- **WHEN** 100 credits are available, game 1 (reserved, likely 100) is running, and game 2 asks for 100
- **THEN** game 2 is offered What Fits or Not Now, and game 1 keeps its 100 until it ends

#### Scenario: Released at the end
- **WHEN** game 1 held 100 and spent 80
- **THEN** 20 is available again once it ends
