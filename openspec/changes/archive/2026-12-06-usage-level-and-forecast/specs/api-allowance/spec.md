## ADDED Requirements

### Requirement: Usage level
Given a run's cost and the app's bands (runs per period: low at or above one number, medium at or above another),
Steward SHALL answer LOW, MEDIUM or HIGH, how many runs a period's allowance covers, and a line saying so. A run that
costs nothing SHALL be LOW.

Checked by: `LevelsTest`

#### Scenario: High
- **WHEN** The Odds API gives 500 credits a month, a followed match costs 23, and the bands are 60 and 25
- **THEN** the level is HIGH, 21 runs, "about 21 a month at 23 credits each"

#### Scenario: Low
- **WHEN** GOAL API gives 1,000 calls a day, a followed match costs 96, and the bands are 10 and 5
- **THEN** the level is LOW, 10 runs

### Requirement: Runs out early
When at least a tenth of the period has gone and what's left would run out before the reset at the rate spent so far,
the allowance's warnings SHALL include a forecast saying when, marked not certain.

Checked by: `ForecastTest`

#### Scenario: Heading for empty
- **WHEN** a 1,000-a-month allowance has spent 600 by the 10th of a 30-day month
- **THEN** a warning says "At this rate it runs out around 17 Nov, 13 days before it resets."

#### Scenario: Lasting
- **WHEN** it has spent 200 by the 10th
- **THEN** there's no such warning and the forecast's `runsOutAt` is null

### Requirement: Keeps running out
At the end of each period Steward SHALL record what was spent, what was refused and when it first ran out; when it ran
out in 3 or more of the last 7 periods, the warnings SHALL say how often, about when, and how much a period would cover
what was asked for.

Checked by: `HistoryTest`

#### Scenario: Four of seven days
- **WHEN** a 1,000-a-day allowance ran out around 18:10 on 4 of the last 7 days, with 1,000 spent and about 350 refused
  each of those days
- **THEN** a warning says "Ran out on 4 of the last 7 days (around 18:10): about 1,400 calls a day would cover what was
  asked for."
