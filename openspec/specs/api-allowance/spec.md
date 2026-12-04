# api-allowance Specification

## Purpose
Keeping an app within each outside API's allowance, and showing it.

## Requirements

### Requirement: Declared allowances
An app SHALL declare each outside API's allowance as an `Allowance` bean: its name, unit, period, reset and an
optional reserve.

Checked by: `StewardTest`

#### Scenario: A daily allowance
- **WHEN** an app declares the Example Trains API with 1,000 calls a day and 50 kept spare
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
- **WHEN** an app with a database declares the Example Trains API's allowance and adds the jar
- **THEN** it has a Steward keeping it, and Steward's table is made

### Requirement: Usage in answers and costs before spending
`Steward.usage` SHALL give an answer's `meta.usage` (spent, left, resetsAt), and `Steward.estimate` SHALL say whether
a planned action fits, for the pop-up that starts it.

Checked by: `StewardTest`

#### Scenario: A pop-up's cost line
- **WHEN** an action would need 12 calls and 488 are left
- **THEN** the estimate reads "12 calls · 488 left"

### Requirement: Priorities
Work SHALL run at a priority: essential work may spend the reserve, normal work stops at it, optional work stops
below the allowance's optional floor (30% of the limit by default).

Checked by: `PrioritiesTest`, `StewardGuardTest`

#### Scenario: Running low
- **WHEN** 320 of 1,000 calls are left, 50 kept spare
- **THEN** optional work may spend 20, normal work 270, essential work 320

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
- **THEN** a 20-call optional refresh is affordable, and it's "use it or lose it"

### Requirement: Mismatch warnings
Steward SHALL warn, saying whether it's certain (the API said it) or possible (a pattern in 3 of the last 5
answers), when the API's limit isn't the declared one, calls cost other than declared, the API's count falls faster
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
`memory`. Kept in memory, after a start it SHALL let optional work spend nothing until the API says its count (an
answer's headers, or the allowance's usage check, asked once the app has started), warn that it hasn't been checked,
and treat a new period as unspent.

Checked by: `MemoryStoreTest`, `StewardAutoConfigurationTest`

#### Scenario: Restarted in memory
- **WHEN** an app restarts with 1,000 calls a day kept in memory, 50 kept spare
- **THEN** optional work may spend 0 and normal work 950, until an answer says 700 are left; then optional work may spend 400

#### Scenario: A usage endpoint
- **WHEN** the app starts with an allowance of 500 credits whose usage check says 400 are left
- **THEN** 400 are left, and optional work may spend 250

### Requirement: Declared action costs
An app SHALL declare an API's actions as base + per unit x units, optionally "up to" (the units passed are the most),
and Steward SHALL give each action's cost for the units the app passes, number first.

Checked by: `ActionsTest`

#### Scenario: Per unit
- **WHEN** "route" is 1 per symbol and the app passes 6 symbols with 902 calls to spend
- **THEN** its line reads "6 calls · 902 left"

#### Scenario: Up to
- **WHEN** "timetables" is up to 1 per day and the app passes 75 as the most
- **THEN** its line reads "up to 75 calls · 902 left"

### Requirement: Nothing overspends
An all-or-nothing action SHALL be refused before it starts unless its most fits; a step-by-step action SHALL have
each call checked and SHALL stop where the allowance can't take the next, saying why.

Checked by: `ActionsTest`

#### Scenario: A batch that might not fit
- **WHEN** a batch is up to 75 calls and 60 are left to spend
- **THEN** it's refused before any call: "75 calls needed, 60 left (50 kept spare) until it resets"

#### Scenario: Running low part-way
- **WHEN** a step-by-step feed starts with 3 calls left above the reserve
- **THEN** it makes 3 calls and stops with "Stopped: 1 calls needed, 0 left (50 kept spare) until it resets"

### Requirement: Measured costs
What each finished run of an action spent (its guarded calls and spends) SHALL be recorded against its settings,
and its likely cost SHALL be the average of its last 10 runs under the same settings once there are 3, else the
declared cost. A run that stopped early SHALL NOT be learnt from.

Checked by: `ActionsTest`

#### Scenario: Learning what a run costs
- **WHEN** 3 runs of "live board" under "every 2 min" cost 78, 84 and 81 calls
- **THEN** its line reads "about 81 calls" for that setting, and the declared cost (90) for "every 5 min"

### Requirement: Plans
Steward SHALL add up a plan of actions against what's left less the reserve: all-or-nothing actions at their most,
step-by-step ones at their likely cost, items after the reset against the next period.

Checked by: `ActionsTest`

#### Scenario: A day's plan
- **WHEN** the plan is a 6-call refresh, a 3-call refresh and 3 feeds of about 80, with 902 to spend
- **THEN** it reads "249 calls · fits · 653 to spare"

#### Scenario: Too much
- **WHEN** the plan is a 950-call backfill now and 120 after the reset, with 902 to spend
- **THEN** it reads "950 calls · 48 short · 120 after the reset"

### Requirement: How many more fit
Steward SHALL say how many more runs of an action fit now at its priority: what's left divided by a run's cost
(learnt, once there are 3 runs under the same settings; "at least" for an "up to" action, counted at its most).

Checked by: `ActionsTest`

#### Scenario: Watching more
- **WHEN** "live board" runs have cost about 81 calls under "every 2 min" and 707 are left to spend
- **THEN** it reads "about 8 more (81 calls each, 707 left)"

### Requirement: A learnt cost far from the declared one
When an action's learnt cost is more than a third away from its declared cost, Steward SHALL warn, as possible.

Checked by: `ActionsTest`

#### Scenario: Declared too high
- **WHEN** "live board" is declared at 135 calls under "every 2 min" and its runs cost 84, 78 and 81
- **THEN** it warns "Possibly "live board" costs about 81 calls under "every 2 min", not 135 as declared."

### Requirement: Any method guarded
A Spring bean's method marked `@Spends(resource, cost)` SHALL be checked before each call, at its own priority if it
gives one (refused when the allowance can't take it, and paced) and counted after; a call that throws SHALL spend nothing.

Checked by: `SpendsTest`

#### Scenario: Three reads a day
- **WHEN** a method costing 1 and one costing 2 have been called on an allowance of 3 reads a day
- **THEN** the next call is refused before it runs: "1 reads needed, 0 left until it resets"

### Requirement: Metrics and an endpoint
In an app with Micrometer, Steward SHALL publish each allowance's left, spent, limit, available per priority,
warnings and refusals, tagged with its API; in an app with Actuator, it SHALL serve them read-only at
`/actuator/steward`.

Checked by: `MetricsTest`, `StewardAutoConfigurationTest`

#### Scenario: Running low
- **WHEN** 900 of 1,000 calls are spent, 50 kept spare, and a 60-call check is refused
- **THEN** `steward.left` is 100, `steward.available` for normal work is 50, and `steward.refused` is 1

