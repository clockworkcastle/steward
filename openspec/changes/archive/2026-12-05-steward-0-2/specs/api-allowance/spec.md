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
minutes unless it says otherwise), just before Steward decides something (a call, an estimate, how many more fit,
whether optional work is affordable, a plan); at most once per re-check time, never for a plain read. Usage headers
SHALL count as a fresh number. A check that fails SHALL leave Steward's own count and add a warning.

Checked by: `RecheckTest`

#### Scenario: Another app used some
- **WHEN** Steward counted 600 left, last heard from the API 20 minutes ago, and the usage check now says 450
- **THEN** the next call is decided on 450

#### Scenario: Headers keep it fresh
- **WHEN** every answer carries `X-RateLimit-Remaining` and calls go every 2 minutes
- **THEN** the usage check is never asked

#### Scenario: Reads don't call the API
- **WHEN** the API's number is 20 minutes old and a page reads what's left, then asks whether a 10-call refresh is affordable
- **THEN** the read asks nothing, and the affordability check asks the usage check once

#### Scenario: The check fails
- **WHEN** the usage check throws
- **THEN** the call is decided on Steward's own count, and a warning says the API's count couldn't be read

### Requirement: The 0.1 name still works
The HTTP client interceptor's 0.1 name SHALL keep working, deprecated, until 1.0.

Checked by: `AllowanceInterceptorTest`

#### Scenario: The old name
- **WHEN** an app still builds its client with the 0.1 interceptor's name
- **THEN** its calls are checked and counted exactly as with the new one

### Requirement: The limit from what's used
When an answer says both what's left and what's used, the limit SHALL be their sum; the configured limit SHALL only
be used until the API has said its own.

Checked by: `AllowanceInterceptorTest`

#### Scenario: The Odds API
- **WHEN** a 500-credit allowance gets an answer with `x-requests-remaining: 19500` and `x-requests-used: 500`
- **THEN** the limit is 20,000 and 19,500 are left

### Requirement: The API refuses
An answer the allowance names as "used up" (by default a 429 whose `Retry-After` is more than a minute away) SHALL NOT be counted as
spent, and SHALL put the count right: from its headers if it has them, else from the usage check if there is one,
else by treating the allowance as empty until its reset or the `Retry-After`.

Checked by: `RefusedByApiTest`

#### Scenario: No headers, no usage check
- **WHEN** Steward counts 100 left and the API answers 429 (which this allowance names as used up) with no usage headers
- **THEN** the next call is refused by Steward without being sent, until the reset

### Requirement: A jump reported
When the API's count falls more than the larger of 10 and 5% of the limit beyond what Steward counted since the API's
last answer, Steward SHALL warn that another app may be using the key, with the numbers, and log it without values
other than the resource and counts.

Checked by: `PrioritiesTest`

#### Scenario: Another app on the key
- **WHEN** the last answer said 600 left, Steward counted 1 call since, and the next answer says 499
- **THEN** it warns "The API's count fell 100 more than our 1 call since its last answer: is another app using this key?"

### Requirement: A usage check's own cost
A usage check SHALL spend what the allowance declares it costs (nothing unless it says), each time it's asked.

Checked by: `RecheckTest`

#### Scenario: A check that costs
- **WHEN** an allowance declares its usage check costs 1 call and it's asked 3 times in a day
- **THEN** 3 calls are counted for the checks

### Requirement: Any Java app
Steward SHALL work in a Java app without Spring: with no Spring jar on the classpath, an app SHALL be able to
declare allowances, keep the count in memory or in a database from a `DataSource`, and have its
`java.net.http.HttpClient` calls checked and counted. A Spring Boot app SHALL need nothing more than the jar, as
before.

Checked by: `NoSpringTest`, `AllowanceHttpClientTest`, `StewardBoundaryTest`

#### Scenario: Plain Java, in a database
- **WHEN** an app with no Spring jar builds a Steward over a SQLite `DataSource` and spends 3 of 1,000 calls
- **THEN** 997 are left, and still 997 after the app starts again

#### Scenario: The JDK's HttpClient
- **WHEN** `AllowanceHttpClient` sends `GET /fixtures/PL` and the answer says `X-RateLimit-Remaining: 587`
- **THEN** Steward has 587 left

#### Scenario: Nothing left
- **WHEN** nothing is left, the reserve included, and `AllowanceHttpClient` is asked to send a request
- **THEN** nothing is sent and `Steward.Refused` is thrown

#### Scenario: Spring stays optional
- **WHEN** Steward is built
- **THEN** none of its core classes uses a Spring or Micrometer class, and every Spring dependency in its `pom.xml` is optional
