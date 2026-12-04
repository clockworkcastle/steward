# api-allowance Specification

## Purpose
Keeping an app within each outside API's allowance, and showing it.

## Requirements

### Requirement: Declared allowances
An app SHALL declare each outside API's allowance as an `Allowance` bean: its name, unit, period, reset and an
optional reserve.

Checked by: `StewardTest`

#### Scenario: A daily allowance
- **WHEN** an app declares the Example Weather API with 1,000 calls a day and 50 kept spare
- **THEN** it has 950 to spend until midnight UTC

### Requirement: No overspending
`Steward.spend` SHALL refuse a call that the allowance (less its reserve) can't take, before the call is made, and
record what each call spent.

Checked by: `StewardTest`

#### Scenario: Not enough left
- **WHEN** 3 credits are left and an action needs 5
- **THEN** it's refused with a 503 saying "5 credits needed, 3 left until it resets", and no call is made

### Requirement: Read back from the vendor
What's left SHALL be read from each answer (the vendor's own count wins over ours), kept across restarts, and never
wiped by a failed or empty answer.

Checked by: `StewardTest`

#### Scenario: The header says less
- **WHEN** we counted 480 left but the answer's `X-RateLimit-Remaining` says 470
- **THEN** 470 is kept and shown

### Requirement: Only the JDK and Spring
Steward SHALL depend on nothing but the JDK and Spring, and a Spring Boot app SHALL get a Steward by adding the jar,
its table made in the app's database if it isn't there.

Checked by: `StewardBoundaryTest`, `StewardAutoConfigurationTest`

#### Scenario: An import creeps in
- **WHEN** `Steward.java` imports `io.github.clockworkcastle.quartermaster.api.Meta`
- **THEN** `StewardBoundaryTest` fails naming the line

#### Scenario: Added to an app
- **WHEN** an app with a database declares the Example Weather API's allowance and adds the jar
- **THEN** it has a Steward keeping it, and Steward's table is made

### Requirement: Usage in answers and costs before spending
`Steward.usage` SHALL give an answer's `meta.usage` (spent, left, resetsAt), and `Steward.estimate` SHALL say whether
a planned action fits, for the pop-up that starts it.

Checked by: `StewardTest`

#### Scenario: A pop-up's cost line
- **WHEN** an action would need 12 calls and 488 are left
- **THEN** the estimate reads "12 calls · 488 left"

### Requirement: Priorities
Work SHALL run at a priority: essential work may spend the reserve, normal work stops at it, background work stops
below the allowance's background floor (30% of the limit by default).

Checked by: `PrioritiesTest`, `StewardGuardTest`

#### Scenario: Running low
- **WHEN** 320 of 1,000 calls are left, 50 kept spare
- **THEN** background work may spend 20, normal work 270, essential work 320

### Requirement: The API's answers read
An allowance SHALL say where its API gives its numbers (X-RateLimit, IETF RateLimit in its earlier or its current structured form, or its own header names); every
answer SHALL be read for what's left, the limit, the reset and the call's real cost (its cost header, else what was
left before less after, else the declared cost), and a guard on an HTTP client SHALL check each request before it's
sent and read each answer, errors included.

Checked by: `PrioritiesTest`, `StewardGuardTest`

#### Scenario: A call that cost 3
- **WHEN** an answer says `x-requests-remaining: 480` and `x-requests-last: 3` for a call declared at 1
- **THEN** 480 are left and the call counts as 3

#### Scenario: The IETF's structured headers
- **WHEN** at 10:00 UTC an answer says `RateLimit: "default";r=15;t=50400` and `RateLimit-Policy: "default";q=100;w=86400`
- **THEN** 15 of 100 are left, and it resets at midnight UTC

Checked by: `RateLimitsTest`

### Requirement: Affordable now
Steward SHALL say whether optional work is affordable at its priority, and that it's a good time when half or more
is unused and the reset is within a tenth of the period.

Checked by: `PrioritiesTest`

#### Scenario: Before midnight
- **WHEN** 900 of 1,000 are left at 22:30 UTC, with the reset at midnight
- **THEN** a 20-call background refresh is affordable, and it's "use it or lose it"

### Requirement: Mismatch warnings
Steward SHALL warn, saying whether it's certain (the API said it) or possible (a pattern in 3 of the last 5
answers), when the API's limit isn't the declared one, calls cost more than declared, the API's count falls faster
than its calls, or no usage headers were read in 20 answers; warnings SHALL NOT change what it allows.

Checked by: `PrioritiesTest`

#### Scenario: Another program on the key
- **WHEN** each call costs 1 but the API's count falls 11 a call for 3 calls
- **THEN** it warns "Possibly something else is using this key: the API's count fell 30 more than our calls lately."

### Requirement: Rate limits are not the allowance
Steward SHALL keep the total an allowance gives (a pace is declared separately): an answer refusing a call as too fast (429 Too Many
Requests) SHALL spend nothing, though what its headers say is still taken; and when an allowance's headers keep
resetting within the hour (3 times), Steward SHALL warn that they're possibly a rate limit's, not the allowance's.

Checked by: `RateLimitsTest`

#### Scenario: Too many requests
- **WHEN** the guarded client gets a 429 with no headers
- **THEN** nothing is spent and 1,000 of 1,000 are still left

#### Scenario: Per-minute headers
- **WHEN** answers at 10:00:10, 10:01:10, 10:02:10 and 10:03:10 give resets of 10:01, 10:02, 10:03 and 10:04
- **THEN** it warns "Possibly these headers are a rate limit's, not the allowance: their reset keeps coming round within the hour."

#### Scenario: A day's reset near midnight
- **WHEN** answers at 23:30, 23:35, 23:40 and 23:45 all give a reset of midnight
- **THEN** there's no warning

### Requirement: A speed limit
An allowance MAY declare a pace (so many calls a second or a minute); a call past it SHALL wait for the next free
slot, or be refused, saying when the next can go, if that's longer than the pace's longest wait.

Checked by: `PaceTest`

#### Scenario: The third call in a minute
- **WHEN** an API allows 2 calls a minute and calls go at 10:00:00, 10:00:20 and 10:00:20
- **THEN** the third waits 40 s and goes at 10:01:00

#### Scenario: Too long to wait
- **WHEN** an API allows 1 call a minute, waiting at most 10 s, and the second call comes 15 s after the first
- **THEN** it's refused: "Too fast: 1 calls a minute, the next can go in 45 s"

### Requirement: Tables made by Steward or the app
Steward SHALL make its tables at start-up if they aren't there, unless `steward.create-tables` is false (the app's
own migrations make them).

Checked by: `StewardAutoConfigurationTest`

#### Scenario: Left to Flyway
- **WHEN** an app with a database sets `steward.create-tables: false`
- **THEN** Steward makes no tables

### Requirement: What counts
When an API's headers don't say what a call cost, an allowance SHALL say which answers it charges for (always, not
errors, not empty answers, or only successful answers with something in them), and the guard SHALL count a free
answer as 0; a call spent by hand MAY take its cost from its answer.

Checked by: `ChargesTest`

#### Scenario: Only answers with data
- **WHEN** an API that charges only for answers with data answers a 500, a 204 and a 200 with a body
- **THEN** 1 call is counted

### Requirement: In the database or in memory
Steward SHALL keep allowances in the app's database, or in memory when there's no database or `steward.store` is
`memory`. Kept in memory, after a start it SHALL let background work spend nothing until the API says its count (an
answer's headers, or the allowance's usage check, asked once the app has started), warn that it hasn't been checked,
and treat a new period as unspent.

Checked by: `MemoryStoreTest`, `StewardAutoConfigurationTest`

#### Scenario: Restarted in memory
- **WHEN** an app restarts with 1,000 calls a day kept in memory, 50 kept spare
- **THEN** background work may spend 0 and normal work 950, until an answer says 700 are left; then background work may spend 400

#### Scenario: A usage endpoint
- **WHEN** the app starts with an allowance of 500 credits whose usage check says 400 are left
- **THEN** 400 are left, and background work may spend 250
