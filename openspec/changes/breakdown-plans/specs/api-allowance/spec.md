## ADDED Requirements

### Requirement: Calls in plans
A list of an action's calls (`Calls`) SHALL be work a plan, a run or a usage level takes. A plan SHALL count a list's
due calls, or every listed call after `all()`; `all()` SHALL change nothing for jobs.

Checked by: `CallsTest`

#### Scenario: The due calls
- **WHEN** "fixtures" (1 each) lists 3 calls, 2 of them due, and the plan is `add(fixtures)` with 902 to spend
- **THEN** `estimate()` reads "2 calls · 902 remaining · fits 451 times"

#### Scenario: From fresh
- **WHEN** the plan is `add(fixtures).all()`
- **THEN** `estimate()` reads "3 calls · 902 remaining · fits 300 times"

#### Scenario: A job is the same either way
- **WHEN** the plan is `add(FIXTURES.times(5)).all()`
- **THEN** `estimate()` reads "5 calls · 902 remaining · fits 180 times"

#### Scenario: Nothing due
- **WHEN** none of its calls are due
- **THEN** `estimate()` costs 0 and fits

### Requirement: The old name until 1.0
`Breakdown` SHALL keep working, deprecated, as a `Calls`, until 1.0.

Checked by: `CallsTest`

#### Scenario: A breakdown in a plan
- **WHEN** the plan is `add(Breakdown.of(FIXTURES, ...))` with 2 of its 3 calls due
- **THEN** `estimate()` reads "2 calls · 902 remaining · fits 451 times"
