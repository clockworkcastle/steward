## ADDED Requirements

### Requirement: Jobs
Work SHALL be passed to Steward as a job: an action with how many times (`times(n)`) or a frequency over a span
(`every(d).over(span)`), optionally `with(values...)` and `costing(Cost)`. An action on its own SHALL count as once.
`estimate`, `room`, `offer`, `run`, `level` and `plan(...).add` SHALL take a job.

Checked by: `JobsTest`

#### Scenario: How many this time
- **WHEN** "fixtures" costs 1 each and the app estimates `FIXTURES.times(5)` with 902 calls to spend
- **THEN** it reads "5 calls · 902 remaining"

#### Scenario: Repeated work
- **WHEN** "live match" costs 2 each and the app estimates `LIVE_MATCH.every(Duration.ofSeconds(120)).over(Duration.ofHours(2))`
- **THEN** the count is 60 (span ÷ frequency, rounded down, at least 1) and it reads "120 calls · 902 remaining"

#### Scenario: Once
- **WHEN** "daily sync" costs 3 and the app estimates `DAILY_SYNC` on its own
- **THEN** it reads "3 calls · 902 remaining"

#### Scenario: A setting that changes what one costs
- **WHEN** the app estimates `REPORT.times(10).with(Detail.FULL).costing(Cost.each(3))`
- **THEN** it reads "30 calls · 902 remaining"

#### Scenario: Not a job
- **WHEN** the app passes `times(-1)`, `every(Duration.ZERO)` or `over(Duration.ZERO)`
- **THEN** it's refused with an `IllegalArgumentException`

### Requirement: The old forms until 1.0
The `(action, units, settings)` forms of `estimate`, `room`, `offer`, `run` and `level`, and `Plan.add(action,
units[, settings])`, SHALL keep working, marked deprecated, giving the same result as the matching job, with their
settings text stored as given.

Checked by: `JobsTest`

#### Scenario: Same answer
- **WHEN** the app calls `estimate(FIXTURES, 5, null)` and `estimate(FIXTURES.times(5))`
- **THEN** both read "5 calls · 902 remaining"

## MODIFIED Requirements

### Requirement: Measured costs
What each finished run of an action spent SHALL be recorded against its job's key: its frequency, then its `with`
values in order (or the old settings text). Its likely cost SHALL be the average of its last 10 runs under the same
key once there are 3, else the declared cost (or the job's `costing`); its most SHALL be the highest of those runs,
else the same. A run that stopped early SHALL NOT be learnt from.

Checked by: `ActionsTest`, `JobsTest`

#### Scenario: Learning what a run costs
- **WHEN** 3 runs of "live match" every 120 s cost 129, 141 and 126 calls
- **THEN** its likely cost is 132 and its most 141 every 120 s, and both are the declared cost (120) every 60 s

#### Scenario: Settings kept apart
- **WHEN** 3 runs of "report" `with(Detail.FULL)` cost 30 each and none have run `with(Detail.SUMMARY)`
- **THEN** its likely cost is 30 with FULL and the declared cost with SUMMARY
