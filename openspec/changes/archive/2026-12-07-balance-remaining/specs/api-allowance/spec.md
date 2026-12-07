## ADDED Requirements

### Requirement: Balance, in remaining
`Steward.balance(resource)` SHALL give an allowance's balance: its limit, what's spent and remaining, the reserve,
what's available, when it starts again, whether the number is the API's own, and its warnings, without calling the
API. Every name and line Steward gives SHALL say "remaining" where it said "left"; the old names SHALL keep working
until 1.0.

Checked by: `BalanceTest`

#### Scenario: A balance
- **WHEN** the Football Scores API has 1,000 calls a day, 50 kept spare, and 48 spent
- **THEN** `balance("scores-api")` has 952 remaining, 48 spent and 902 available, and makes no call

#### Scenario: Every balance
- **WHEN** two allowances are declared, "scores-api" then "football-db"
- **THEN** `balances()` gives both, in that order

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
- **THEN** the gauge `steward.remaining` is 100 (and `steward.left`, until 1.0, is too)

#### Scenario: The old names, until 1.0
- **WHEN** an app still calls `now("scores-api").left()` and declares `left-header: x-calls-left`
- **THEN** it gets 952 and reads `x-calls-left`, as before
