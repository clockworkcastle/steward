## ADDED Requirements

### Requirement: What a piece of work calls
Given an app's `Breakdown` (a declared action and its calls in order, each with a label, what it's for, a group,
whether it's due and optionally why not), Steward SHALL answer the API, the action's priority and unit, how many calls are due of how many,
each call numbered among the due ones in order (none when not due), and the due calls' cost line. It SHALL make no
calls and hold nothing.

Checked by: `BreakdownTest`

#### Scenario: Squads
- **WHEN** "squads" (normal, ranged, 1 call each) lists Brentford (not due), Peterborough (due) and Oxford (due)
- **THEN** the answer is priority NORMAL, 2 due of 3, Brentford unnumbered with its reason, Peterborough 1, Oxford 2,
  and "up to 2 calls"

#### Scenario: Credits
- **WHEN** "bet window" (essential, 1 credit each) on an API counting credits lists 5 due markets
- **THEN** the answer is priority ESSENTIAL, unit "credits", 5 due of 5 and "5 credits"

### Requirement: Breakdowns on the endpoint
With Actuator, `GET /actuator/steward/{api}/{action}` SHALL answer the breakdown of the app's `Breakdown` bean for that
action on that API, and a 404 when there's none. It SHALL be read-only and exposed only as the `steward` endpoint is.

Checked by: `BreakdownTest`, `StewardAutoConfigurationTest`

#### Scenario: Declared
- **WHEN** an app has a `Breakdown` bean for "squads" on "goal-api"
- **THEN** `/actuator/steward/goal-api/squads` answers its calls

#### Scenario: Not declared
- **WHEN** `/actuator/steward/goal-api/highlights` is asked and there's no breakdown for it
- **THEN** the answer is 404
