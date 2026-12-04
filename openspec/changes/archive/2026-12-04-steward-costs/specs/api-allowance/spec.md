## ADDED Requirements

### Requirement: Declared action costs
An app SHALL declare an API's actions as base + per unit x units, optionally "up to" (the units passed are the most),
and Steward SHALL give each action's cost for the units the app passes, number first.

Checked by: `ActionsTest`

#### Scenario: Per unit
- **WHEN** "watchlist refresh" is 1 per symbol and the app passes 6 symbols with 902 calls to spend
- **THEN** its line reads "6 calls · 902 left"

#### Scenario: Up to
- **WHEN** "history backfill" is up to 1 per day and the app passes 75 as the most
- **THEN** its line reads "up to 75 calls · 902 left"

### Requirement: Nothing overspends
An all-or-nothing action SHALL be refused before it starts unless its most fits; a step-by-step action SHALL have
each call checked and SHALL stop where the allowance can't take the next, saying why.

Checked by: `ActionsTest`

#### Scenario: A batch that might not fit
- **WHEN** a batch is up to 75 calls and 60 are left to spend
- **THEN** it's refused before any call: "75 calls needed, 60 left (50 kept spare) until it resets"

#### Scenario: Running low part-way
- **WHEN** a step-by-step feed starts with 3 calls left above the reserve
- **THEN** it makes 3 calls and stops with "Stopped: 1 calls needed, 0 left (50 kept spare) until it resets"

### Requirement: Measured costs
What each finished run of an action spent (its guarded calls and spends) SHALL be recorded against its settings,
and its likely cost SHALL be the average of its last 10 runs under the same settings once there are 3, else the
declared cost. A run that stopped early SHALL NOT be learnt from.

Checked by: `ActionsTest`

#### Scenario: Learning what a run costs
- **WHEN** 3 runs of "live feed" under "every 2 min" cost 78, 84 and 81 calls
- **THEN** its line reads "about 81 calls" for that setting, and the declared cost (90) for "every 5 min"

### Requirement: Plans
Steward SHALL add up a plan of actions against what's left less the reserve: all-or-nothing actions at their most,
step-by-step ones at their likely cost, items after the reset against the next period.

Checked by: `ActionsTest`

#### Scenario: A day's plan
- **WHEN** the plan is a 6-call refresh, a 3-call refresh and 3 feeds of about 80, with 902 to spend
- **THEN** it reads "249 calls · fits · 653 to spare"

#### Scenario: Too much
- **WHEN** the plan is a 950-call backfill now and 120 after the reset, with 902 to spend
- **THEN** it reads "950 calls · 48 short · 120 after the reset"

### Requirement: How many more fit
Steward SHALL say how many more runs of an action fit now at its priority: what's left divided by a run's cost
(learnt, once there are 3 runs under the same settings; "at least" for an "up to" action, counted at its most).

Checked by: `ActionsTest`

#### Scenario: Watching more
- **WHEN** "live feed" runs have cost about 81 calls under "every 2 min" and 707 are left to spend
- **THEN** it reads "about 8 more (81 calls each, 707 left)"
