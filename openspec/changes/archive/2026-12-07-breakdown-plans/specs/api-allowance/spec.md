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

## MODIFIED Requirements

### Requirement: What a piece of work calls
Given an app's `Calls` (a declared action and its calls in order, each with a label, what it's for, a group,
whether it's due and optionally why not), Steward SHALL answer the API, the action's priority and unit, how many calls are due of how many,
each call numbered among the due ones in order (none when not due), and the due calls' cost line. It SHALL make no
calls and hold nothing.

Checked by: `CallsTest`

#### Scenario: Squads
- **WHEN** "squads" (normal, ranged, 1 call each) lists Brentford (not due), Peterborough (due) and Oxford (due)
- **THEN** the answer is priority NORMAL, 2 due of 3, Brentford unnumbered with its reason, Peterborough 1, Oxford 2,
  and "up to 2 calls"

#### Scenario: Credits
- **WHEN** "bet window" (essential, 1 credit each) on an API counting credits lists 5 due markets
- **THEN** the answer is priority ESSENTIAL, unit "credits", 5 due of 5 and "5 credits"

### Requirement: Breakdowns on the endpoint
With Actuator, `GET /actuator/steward/{api}/{action}` SHALL answer the calls of the app's `Calls` bean (or deprecated
`Breakdown` bean) for that action on that API, and a 404 when there's none. It SHALL be read-only and exposed only as
the `steward` endpoint is.

Checked by: `CallsTest`, `StewardAutoConfigurationTest`

#### Scenario: Declared
- **WHEN** an app has a `Calls` bean for "squads" on "goal-api"
- **THEN** `/actuator/steward/goal-api/squads` answers its calls

#### Scenario: Not declared
- **WHEN** `/actuator/steward/goal-api/highlights` is asked and there's no list of calls for it
- **THEN** the answer is 404
