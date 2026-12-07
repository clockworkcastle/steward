## MODIFIED Requirements

### Requirement: Declared allowances
An app SHALL declare each outside API's allowance either as an `Allowance` bean or under `steward.allowances` in its
configuration: its name, unit, period, reset and an optional reserve. An allowance in configuration SHALL be able to
set every option a bean can, except a usage check that needs something from outside configuration (such as an API
key kept in the app's database). A wrong value SHALL stop the app at start-up, naming the allowance and the setting.
A name declared both ways SHALL stop the app at start-up, saying which.

Checked by: `StewardTest`, `ConfiguredAllowancesTest`

#### Scenario: A daily allowance
- **WHEN** an app declares the Football Scores API with 1,000 calls a day and 50 kept spare
- **THEN** it has 950 to spend until midnight UTC

#### Scenario: In configuration
- **WHEN** `steward.allowances.scores-api` has `limit: 1000`, `period: day`, `reserve: 50` and `headers: x-ratelimit`
- **THEN** Steward keeps a "scores-api" allowance of 1,000 calls a day, 50 kept spare, read from `X-RateLimit-*`

#### Scenario: Its own reset header
- **WHEN** `left-header: x-calls-left`, `reset-header: x-calls-reset` and `reset-format: epoch-seconds`, and a
  response says `x-calls-left: 412` and `x-calls-reset: 1796688000`
- **THEN** 412 are left, starting again at 2026-12-08 00:00 UTC

#### Scenario: How long a call waits for the pace
- **WHEN** `pace: 10/minute` and `pace-wait: 5s`, and the next free slot is 40 seconds away
- **THEN** the call is refused at once ("Too fast: 10 calls a minute, the next can go in 40 s"), not held

#### Scenario: Its own used-up rule
- **WHEN** `used-up-status: 401` and `used-up-retry-after: 0s`, and the API answers a call with 401 and no
  `Retry-After`
- **THEN** that call isn't counted and nothing more is sent until the reset, as for a bean whose `usedUp` says 401

#### Scenario: A usage endpoint
- **WHEN** `usage-url: https://api.football-scores.example/usage` and `headers: x-ratelimit`, and Steward keeps its
  count in memory, and at start-up that address answers `X-RateLimit-Remaining: 587`, `X-RateLimit-Limit: 1000`
- **THEN** 587 of 1,000 are left before any call is made, and the usage request itself isn't counted (`usage-cost`
  0)

#### Scenario: A usage endpoint's cost
- **WHEN** `usage-url` is set with `usage-cost: 1`, and Steward asks it once
- **THEN** 1 is counted for the check

#### Scenario: A wrong value
- **WHEN** `steward.allowances.scores-api.reset-format: unix`
- **THEN** the app doesn't start, and the error names `steward.allowances.scores-api.reset-format` and its choices
  (`epoch-seconds`, `seconds-from-now`, `iso-8601`)

#### Scenario: A usage endpoint without headers
- **WHEN** `usage-url` is set and `headers` is `none` (no own header names either)
- **THEN** the app doesn't start, and the error says the usage endpoint is read with the allowance's headers

#### Scenario: Declared twice
- **WHEN** "scores-api" is both a bean and in `steward.allowances`
- **THEN** the app doesn't start, and the error names "scores-api"
