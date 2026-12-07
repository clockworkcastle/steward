## ADDED Requirements

### Requirement: A plan's breakdown
`plan.breakdown()` SHALL give one answer per piece of work, in the order added: for a list of calls, its calls with
the due ones numbered (all of them after `all()`); for a job or an action, its count and cost with no calls; work after
the reset with " after the reset" in its cost line. It SHALL make no calls and hold nothing.

Checked by: `CallsTest`

#### Scenario: Calls and a job
- **WHEN** the plan adds "fixtures" (1 each) listing 3 calls, 2 due, then `LIVE_MATCH.times(60)` (2 each)
- **THEN** the breakdown is "fixtures": 2 due of 3, "2 calls", the due ones numbered 1 and 2; then "live match": 60 of 60, "120 calls", no calls

#### Scenario: All of them
- **WHEN** the same plan is read after `all()`
- **THEN** "fixtures" is 3 due of 3, "3 calls", numbered 1 to 3

#### Scenario: After the reset
- **WHEN** the plan has `afterTheReset(FIXTURES.times(40))`
- **THEN** its answer's cost reads "40 calls after the reset"
