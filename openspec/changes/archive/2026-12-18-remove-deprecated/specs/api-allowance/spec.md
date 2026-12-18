## MODIFIED Requirements

### Requirement: Balance, in remaining
`Steward.balance(resource)` SHALL give an allowance's balance: its limit, what's spent and remaining, the reserve,
what's available, when it starts again, whether the number is the API's own, and its warnings, without calling the
API. Every name and line Steward gives SHALL say "remaining", never "left".

Checked by: `BalanceTest`

#### Scenario: A balance
- **WHEN** the Football Scores API has 1,000 calls a day, 50 kept spare, and 48 spent
- **THEN** `balance("scores-api")` has 952 remaining, 48 spent and 902 available, and makes no call

#### Scenario: Every balance
- **WHEN** two allowances are declared, "scores-api" then "football-db"
- **THEN** `all()` gives both, in that order

#### Scenario: A cost line
- **WHEN** an action would need 12 calls and 488 remain
- **THEN** its estimate reads "12 calls · 488 remaining"

#### Scenario: A refusal
- **WHEN** 3 credits remain and an action needs 5
- **THEN** it's refused saying "5 credits needed, 3 remaining until it resets"

#### Scenario: Its own header name
- **WHEN** `steward.allowances.scores-api.remaining-header: x-calls-remaining` and a response says
  `x-calls-remaining: 412`
- **THEN** 412 remain

#### Scenario: The metric
- **WHEN** 100 remain of "scores-api"
- **THEN** the gauge `steward.remaining` is 100

#### Scenario: The old names, until 1.0
- **WHEN** an app written for 0.11 calls `now("scores-api").left()`
- **THEN** it no longer compiles: `balance("scores-api").remaining()` gives the same 952

### Requirement: Breakdowns on the endpoint
With Actuator, `GET /actuator/steward/{api}/{action}` SHALL answer the calls of the app's `Calls` bean for that action
on that API, and a 404 when there's none. It SHALL be read-only and exposed only as the `steward` endpoint is.

Checked by: `CallsTest`, `StewardAutoConfigurationTest`

#### Scenario: Declared
- **WHEN** an app has a `Calls` bean for "squads" on "goal-api"
- **THEN** `/actuator/steward/goal-api/squads` answers its calls

#### Scenario: Not declared
- **WHEN** `/actuator/steward/goal-api/highlights` is asked and there's no list of calls for it
- **THEN** the answer is 404

### Requirement: Priorities
Work SHALL run at a priority: essential work may spend the reserve, normal work stops at it, optional work stops
below the allowance's optional floor (30% of the limit by default).

Checked by: `PrioritiesTest`, `AllowanceInterceptorTest`

#### Scenario: Running low
- **WHEN** 320 of 1,000 calls are left, 50 kept spare
- **THEN** optional work may spend 20, normal work 270, essential work 320

## REMOVED Requirements

### Requirement: The 0.1 name still works
**Reason**: `StewardGuard` is removed; nothing uses it.
**Migration**: use `AllowanceInterceptor`.

### Requirement: The old forms until 1.0
**Reason**: the `(action, units, settings)` forms, `Room`, `Level.times()`, `plan(resource)`, `Plan.add(action, units…)`,
`afterTheReset(action, units, settings)`, `total()` and `Plan.offer()` are removed; nothing uses them.
**Migration**: pass a job (`action.times(n)`, `action.every(…).over(…)`) to `plan().add(…)`, and read it with
`estimate()`, `breakdown()` or `confirmation()`; `Level.howMany()` for `times()`.

### Requirement: The old name until 1.0
**Reason**: `Breakdown` is removed; nothing uses it.
**Migration**: use `Calls`.

### Requirement: The spend forms until 1.0
**Reason**: `Steward.spend(...)` (three forms) is removed; nothing uses it.
**Migration**: `steward.call(resource).cost(cost).run(call)`, `.importance(priority)` for a priority, and
`.costAtMost(most).run(call, costFrom)` for a cost from the response.

