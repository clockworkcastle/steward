## ADDED Requirements

### Requirement: Jobs
Work SHALL be passed to Steward as a job: an action with how many times (`times(n)`) or a frequency over a span
(`every(d).over(span)`). An action on its own SHALL count as once. `run` and `level` SHALL take a job.

Checked by: `JobsTest`

#### Scenario: Repeated work
- **WHEN** the app runs `LIVE_MATCH.every(Duration.ofSeconds(120)).over(Duration.ofHours(2))`
- **THEN** the count is 60 (span ÷ frequency, rounded down, at least 1)

#### Scenario: Not a job
- **WHEN** the app passes `times(-1)`, `every(Duration.ZERO)` or `over(Duration.ZERO)`
- **THEN** it's refused with an `IllegalArgumentException`

### Requirement: Plans of jobs
Work SHALL be estimated or confirmed through a plan: `steward.plan()`, then `add(job)` and `afterTheReset(job)` any
number of times, read with `estimate()` or `confirmation()`. The plan's allowance SHALL be its jobs' allowance.

Checked by: `JobsTest`

#### Scenario: One job
- **WHEN** "fixtures" costs 1 each and the plan is `add(FIXTURES.times(5))` with 902 calls to spend
- **THEN** `estimate()` reads "5 calls · 902 remaining · fits 180 times"

#### Scenario: Several jobs
- **WHEN** the plan adds `FIXTURES.times(5)` and `LIVE_MATCH.every(Duration.ofSeconds(120)).over(Duration.ofHours(2))` (2 each), with 902 to spend
- **THEN** `estimate()` reads "125 calls · fits · 777 to spare"

#### Scenario: Once
- **WHEN** "daily sync" costs 3 and the plan is `add(DAILY_SYNC)`
- **THEN** `estimate()` reads "3 calls · 902 remaining · fits 300 times"

#### Scenario: How many more fit
- **WHEN** the plan is one live match that has cost about 81 calls every 120 s, with 659 to spend
- **THEN** `estimate()` has `cost` 81, `remaining` 659, `fits` true, `howMany` 8, and reads "about 81 calls · 659 remaining · fits 8 times"

#### Scenario: Doesn't fit
- **WHEN** the plan is `add(BACKFILL.times(1000))` at 1 each with 902 to spend
- **THEN** `estimate()` has `fits` false and `howMany` 0, and reads "1000 calls needed, 902 remaining until it resets"

#### Scenario: Asking the user
- **WHEN** the plan adds `FIXTURES.times(5)` and is read with `confirmation()`
- **THEN** it gives the same choices `offer()` gave for that work

#### Scenario: Two allowances
- **WHEN** a plan adds a "scores-api" job and then an "odds-api" job
- **THEN** the second is refused with an `IllegalArgumentException`

### Requirement: The old forms until 1.0
`estimate`, `offer`, `room` (and `Room`), `run` and `level` with `(action, units, settings)`, `Level.times()`, `plan(resource)`,
`Plan.add(action, units[, settings])`, `afterTheReset(action, units, settings)`, `total()` and `Plan.offer()` SHALL
keep working, marked deprecated, giving the same result as the matching job or plan, with their settings text stored
as given.

Checked by: `JobsTest`

#### Scenario: Same answer
- **WHEN** the app calls `steward.estimate(FIXTURES, 5, null)` and `steward.plan().add(FIXTURES.times(5)).estimate()`
- **THEN** both have cost 5, 902 remaining and fit; the old one reads "5 calls · 902 remaining"

## MODIFIED Requirements

### Requirement: Measured costs
What each finished run of an action spent SHALL be recorded against its job's key: its frequency (or the old settings
text). Its likely cost SHALL be the average of its last 10 runs under the same key once there are 3, else the
declared cost; its most SHALL be the highest of those runs, else the declared cost. A run that stopped early SHALL NOT
be learnt from.

Checked by: `ActionsTest`, `JobsTest`

#### Scenario: Learning what a run costs
- **WHEN** 3 runs of "live match" every 120 s cost 129, 141 and 126 calls
- **THEN** its likely cost is 132 and its most 141 every 120 s, and both are the declared cost (120) every 60 s
