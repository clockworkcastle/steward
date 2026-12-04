## MODIFIED Requirements

### Requirement: Declared allowances
An app SHALL declare each outside API's allowance either as an `Allowance` bean or under `steward.allowances` in its
configuration: its name, unit, period, reset and an optional reserve. A name declared both ways SHALL stop the app
at start-up, saying which.

Checked by: `StewardTest`, `ConfiguredAllowancesTest`

#### Scenario: A daily allowance
- **WHEN** an app declares the Football Scores API with 1,000 calls a day and 50 kept spare
- **THEN** it has 950 to spend until midnight UTC

#### Scenario: In configuration
- **WHEN** `steward.allowances.scores-api` has `limit: 1000`, `period: day`, `reserve: 50` and `headers: x-ratelimit`
- **THEN** Steward keeps a "scores-api" allowance of 1,000 calls a day, 50 kept spare, read from `X-RateLimit-*`

#### Scenario: Declared twice
- **WHEN** "scores-api" is both a bean and in `steward.allowances`
- **THEN** the app doesn't start, and the error names "scores-api"

### Requirement: No overspending
`Steward.spend` SHALL refuse a call that the allowance (less its reserve) can't take, before the call is made, and
record what each call spent. A refusal reaching a Spring web request SHALL answer 503 with the reason and a
`Retry-After` of the seconds until it can go (the reset, or the next free slot under a speed limit), with no
handler in the app; its message SHALL be the plain reason.

Checked by: `StewardTest`, `RefusedTest`

#### Scenario: Not enough left
- **WHEN** 3 credits are left and an action needs 5
- **THEN** it's refused with a 503 saying "5 credits needed, 3 left until it resets", and no call is made

#### Scenario: Retry-After
- **WHEN** a call is refused at 23:00 UTC and the allowance resets at midnight UTC
- **THEN** the 503 says `Retry-After: 3600`

### Requirement: The API's answers read
An allowance SHALL say which headers its API gives its numbers in. Every answer SHALL be read for what's left, the
limit, the reset and the call's real cost (its cost header, else what was left before less after, else the declared
cost). An interceptor on an HTTP client SHALL check each request before it's sent and read each answer, errors
included.

Checked by: `PrioritiesTest`, `AllowanceInterceptorTest`, `RateLimitsTest`

#### Scenario: A call that cost 3
- **WHEN** an answer says `x-requests-remaining: 480` and `x-requests-last: 3` for a call declared at 1
- **THEN** 480 are left and the call counts as 3

#### Scenario: The IETF's structured headers
- **WHEN** at 10:00 UTC an answer says `RateLimit: "default";r=15;t=50400` and `RateLimit-Policy: "default";q=100;w=86400`
- **THEN** 15 of 100 are left, and it resets at midnight UTC

### Requirement: Measured costs
What each finished run of an action spent (its guarded calls and spends) SHALL be recorded against its settings,
and its likely cost SHALL be the average of its last 10 runs under the same settings once there are 3, else the
declared cost; its most SHALL be the highest of those runs, else the declared cost. A run that stopped early SHALL
NOT be learnt from.

Checked by: `ActionsTest`

#### Scenario: Learning what a run costs
- **WHEN** 3 runs of "live match" under "refresh 120 s" cost 129, 141 and 126 calls
- **THEN** its likely cost is 132 and its most 141 for that setting, and both are the declared cost (120) for "refresh 60 s"

## ADDED Requirements

### Requirement: Re-checked when old
An allowance with a usage check SHALL be asked again when the API's own number is older than its re-check time (15
minutes unless it says otherwise), just before Steward decides whether a call goes, an estimate or how many more
fit; at most once per re-check time, and never while the app makes no calls. An answer's usage headers SHALL count
as a fresh number. A check that fails SHALL leave Steward's own count and add a warning.

Checked by: `RecheckTest`

#### Scenario: Another app used some
- **WHEN** Steward counted 600 left, last heard from the API 20 minutes ago, and the usage check now says 450
- **THEN** the next call is decided on 450

#### Scenario: Headers keep it fresh
- **WHEN** every answer carries `X-RateLimit-Remaining` and calls go every 2 minutes
- **THEN** the usage check is never asked

#### Scenario: The check fails
- **WHEN** the usage check throws
- **THEN** the call is decided on Steward's own count, and a warning says the API's count couldn't be read

### Requirement: The 0.1 name still works
The HTTP client interceptor's 0.1 name SHALL keep working, deprecated, until 1.0.

Checked by: `AllowanceInterceptorTest`

#### Scenario: The old name
- **WHEN** an app still builds its client with the 0.1 interceptor's name
- **THEN** its calls are checked and counted exactly as with the new one

### Requirement: A usage check's own cost
A usage check SHALL spend what the allowance declares it costs (nothing unless it says), each time it's asked.

Checked by: `RecheckTest`

#### Scenario: A check that costs
- **WHEN** an allowance declares its usage check costs 1 call and it's asked 3 times in a day
- **THEN** 3 calls are counted for the checks
