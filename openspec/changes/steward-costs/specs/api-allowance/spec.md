## ADDED Requirements

### Requirement: Declared action costs
An app SHALL declare an API's actions as base + per unit x units, optionally a range (least, likely, most), and
Steward SHALL give each action's cost for the units the app passes, number first.

Checked by: no test yet

#### Scenario: Per unit
- **WHEN** "forecast refresh" is 1 per city and the app passes 6 cities with 902 calls to spend
- **THEN** its line reads "6 calls · 902 left"

#### Scenario: Up to
- **WHEN** "station refresh" is up to 1 per station and the app passes 75 as the most
- **THEN** its line reads "up to 75 calls · 902 left"

### Requirement: Nothing overspends
An all-or-nothing action SHALL be refused before it starts unless its most fits; a step-by-step action SHALL have
each call checked and SHALL stop at the reserve with a warning.

Checked by: no test yet

#### Scenario: A batch that might not fit
- **WHEN** a batch is up to 75 calls and 60 are left to spend
- **THEN** it's refused before any call

#### Scenario: Running low part-way
- **WHEN** a step-by-step feed has made 40 calls and 3 are left above the reserve
- **THEN** the 4th call after is refused and the feed stops with "Stopped: 3 calls left until it resets"

### Requirement: Measured costs
Every spend SHALL be recorded against its action, run and settings, and an action's likely cost SHALL be the average
of its last 10 runs under the same settings once there are 3, else the declared cost.

Checked by: no test yet

#### Scenario: Learning what a run costs
- **WHEN** 3 runs of "live feed" under "every 2 min" cost 78, 84 and 81 calls
- **THEN** its line reads "about 81 calls" for that setting, and the declared cost for "every 5 min"

### Requirement: Plans
Steward SHALL add up a plan of actions against what's left less the reserve: batches at their most, step-by-step
work at its likely cost, items after the reset against the next period.

Checked by: no test yet

#### Scenario: A day's plan
- **WHEN** the plan is a 6-call refresh, a 3-call refresh and 3 feeds of about 80, with 902 to spend
- **THEN** it answers 249 calls, fits, 653 to spare
