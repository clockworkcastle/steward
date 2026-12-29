# api-allowance Specification

## Purpose
Keeping an app within each outside API's allowance, and showing it.

## Requirements

### Requirement: Names that can't clash
The types an app implements or injects SHALL carry Steward's name (`Steward`, `StewardAllowance`, `StewardAction`,
`StewardEndpoints`, `StewardActions`); what Steward hands back
(`Plan`, `Job`, `Calls`, `Level`, `ActionInfo`…) and its annotations SHALL keep plain names. Steward's
own Spring wiring (`StewardWebController`, `StewardActuatorEndpoint`, `StewardUserFilter`,
`SpendsPostProcessor`, `RefusedAdvice`) SHALL NOT be public.

Checked by: `NamesTest`, `PublicApiTest`

#### Scenario: Another library's Action
- **WHEN** an app's file imports Steward's action interface and another library's `Action`
- **THEN** both are imported by name, since Steward's is `StewardAction`; no class named `Action`, `Allowance`, `Endpoints` or `Actions` is left in Steward's package

### Requirement: Declared allowances
An app SHALL declare each outside API's allowance either as a `StewardAllowance` bean or under `steward.allowances` in its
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
- **THEN** it's refused with a 503 saying "5 credits needed, 3 remaining until it resets", and no call is made

#### Scenario: Retry-After
- **WHEN** a call is refused at 23:00 UTC and the allowance resets at midnight UTC
- **THEN** the 503 says `Retry-After: 3600`

### Requirement: Read back from the vendor
What's left SHALL be read from each answer (the vendor's own count wins over ours), kept across restarts, and never
wiped by a failed or empty answer.

Checked by: `StewardTest`

#### Scenario: The header says less
- **WHEN** we counted 480 remaining but the answer's `X-RateLimit-Remaining` says 470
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
`Steward.usage` SHALL give an answer's `meta.usage` (spent, left, resetsAt), and `steward.estimate(...)` SHALL say
whether planned work is affordable, in one `Estimate`, for the pop-up that starts it.

Checked by: `StewardTest`, `EstimateTest`

#### Scenario: A pop-up's cost line
- **WHEN** `steward.estimate("scores-api", 12)` is asked with 488 left
- **THEN** it reads "12 calls · 488 remaining · fits 40 times"

### Requirement: Priorities
Work SHALL run at a priority: essential work may spend the reserve, normal work stops at it, optional work stops
below the allowance's optional floor (30% of the limit by default).

Checked by: `PrioritiesTest`, `AllowanceInterceptorTest`

#### Scenario: Running low
- **WHEN** 320 of 1,000 calls are left, 50 kept spare
- **THEN** optional work may spend 20, normal work 270, essential work 320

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

### Requirement: Affordable now
An estimate SHALL say whether work is affordable at its priority (`affordable()`), and that it's a good time
(`useItOrLoseIt()`) when half or more is unused and the reset is within a tenth of the period.

Checked by: `PrioritiesTest`

#### Scenario: Before midnight
- **WHEN** 900 of 1,000 are left at 22:30 UTC, with the reset at midnight
- **THEN** `steward.estimate(...)` of a 20-call optional refresh is affordable, and `useItOrLoseIt()` is true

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
- **THEN** it's refused: "Too fast: 1 call a minute, the next can go in 45 s"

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
- **THEN** its line reads "6 calls · 902 remaining"

#### Scenario: Up to
- **WHEN** "timetables" is up to 1 per day and the app passes 75 as the most
- **THEN** its line reads "up to 75 calls · 902 remaining"

### Requirement: Nothing overspends
An all-or-nothing action SHALL be refused before it starts unless its most fits; a step-by-step action SHALL have
each call checked and SHALL stop where the allowance can't take the next, saying why.

Checked by: `ActionsTest`

#### Scenario: A batch that might not fit
- **WHEN** a batch is up to 75 calls and 60 are left to spend
- **THEN** it's refused before any call: "75 calls needed, 60 remaining (50 kept spare) until it resets"

#### Scenario: Running low part-way
- **WHEN** a step-by-step feed starts with 3 calls left above the reserve
- **THEN** it makes 3 calls and stops with "Stopped: 1 call needed, 0 remaining (50 kept spare) until it resets"

### Requirement: Measured costs
What each finished run of an action spent SHALL be recorded against its job's key: its frequency (or the old settings
text). Its likely cost SHALL be the average of its last 10 runs under the same key once there are 3, else the
declared cost; its most SHALL be the highest of those runs, else the declared cost. A run that stopped early SHALL NOT
be learnt from.

Checked by: `ActionsTest`, `JobsTest`

#### Scenario: Learning what a run costs
- **WHEN** 3 runs of "live match" every 120 s cost 129, 141 and 126 calls
- **THEN** its likely cost is 132 and its most 141 every 120 s, and both are the declared cost (120) every 60 s

### Requirement: Runs inside runs
A run inside another (an endpoint call inside an action) SHALL count towards both, and a held run's hold SHALL NOT stop
the calls inside it.

Checked by: `NestedRunsTest`

#### Scenario: Endpoint calls inside an action
- **WHEN** a "refresh" action makes 2 endpoint calls of 1 call each
- **THEN** the refresh's run records 2 calls, each endpoint's run records 1, and 2 calls are counted in all

#### Scenario: A held action
- **WHEN** a held action holding all 3 remaining calls makes 1 endpoint call
- **THEN** the call is made, and 2 remain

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
An estimate SHALL say how many more runs of an action fit now at its priority (`howMany()`): what's left divided by a run's cost
(learnt, once there are 3 runs under the same settings; "at least" for an "up to" action, counted at its most).

Checked by: `ActionsTest`

#### Scenario: Watching more
- **WHEN** "live board" runs have cost about 81 calls under "every 2 min" and 707 are left to spend
- **THEN** it reads "about 8 more (81 calls each, 707 remaining)"

### Requirement: A learnt cost far from the declared one
When an action's learnt cost is more than a third away from its declared cost, Steward SHALL warn, as possible.

Checked by: `ActionsTest`

#### Scenario: Declared too high
- **WHEN** "live board" is declared at 135 calls under "every 2 min" and its runs cost 84, 78 and 81
- **THEN** it warns "Possibly "live board" costs about 81 calls under "every 2 min", not 135 as declared."

### Requirement: Any method guarded
A Spring bean's method marked `@Spends(value, cost)` (`@Spends("trains-api")` for a cost of 1) SHALL be checked before
each call, at its own priority if it gives one (refused when the allowance can't take it, and paced) and counted after;
a call that throws SHALL spend nothing.

Checked by: `SpendsTest`

#### Scenario: Three calls a day
- **WHEN** a method costing 1 and one costing 2 have been called on an allowance of 3 calls a day
- **THEN** the next call is refused before it runs: "1 call needed, 0 remaining until it resets"

### Requirement: Metrics and an endpoint
In an app with Micrometer, Steward SHALL publish each allowance's remaining, spent, limit, available per priority,
warnings and refusals, tagged with its API; in an app with Actuator, it SHALL serve them read-only at
`/actuator/steward`.

Checked by: `MetricsTest`, `StewardAutoConfigurationTest`

#### Scenario: Running low
- **WHEN** 900 of 1,000 calls are spent, 50 kept spare, and a 60-call check is refused
- **THEN** `steward.remaining` is 100, `steward.available` for normal work is 50, and `steward.refused` is 1

### Requirement: Re-checked when old
An allowance with a usage check SHALL be asked again when the API's own number is older than its re-check time (15
minutes unless it says otherwise), just before Steward decides something (a call, an estimate, how many more fit,
whether optional work is affordable, a plan); at most once per re-check time, never for a plain read. Usage headers
SHALL count as a fresh number. A check that fails SHALL leave Steward's own count and add a warning.

Checked by: `RecheckTest`

#### Scenario: Another app used some
- **WHEN** Steward counted 600 remaining, last heard from the API 20 minutes ago, and the usage check now says 450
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
- **WHEN** Steward counts 100 remaining and the API answers 429 (which this allowance names as used up) with no usage headers
- **THEN** the next call is refused by Steward without being sent, until the reset

### Requirement: A jump reported
When the API's count falls more than the larger of 10 and 5% of the limit beyond what Steward counted since the API's
last answer, Steward SHALL warn that another app may be using the key, with the numbers, and log it without values
other than the resource and counts.

Checked by: `PrioritiesTest`

#### Scenario: Another app on the key
- **WHEN** the last answer said 600 remaining, Steward counted 1 call since, and the next answer says 499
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
- **THEN** Steward has 587 remaining

#### Scenario: Nothing left
- **WHEN** nothing is left, the reserve included, and `AllowanceHttpClient` is asked to send a request
- **THEN** nothing is sent and `Steward.Refused` is thrown

#### Scenario: Spring stays optional
- **WHEN** Steward is built
- **THEN** none of its core classes uses a Spring or Micrometer class, and every Spring dependency in its `pom.xml` is optional

### Requirement: When to ask before spending
Before work that costs, Steward SHALL say whether to ask the person first, and why: when the work doesn't fit at its
priority, when it would cross a priority's line, or when it costs more than the allowance's ask-above share of what's
left (10% unless declared). Otherwise it SHALL say not to ask.

Checked by: `OfferTest`

#### Scenario: Small work just runs
- **WHEN** 902 calls are left for normal work and fetching 5 competitions' fixtures costs 5 calls
- **THEN** it doesn't ask, and the one choice is "5 calls · 902 remaining"

#### Scenario: Big work asks
- **WHEN** 902 calls are left and following a match is learnt to cost about 132 calls
- **THEN** it asks, saying "about 132 calls is 15% of the 902 remaining"

#### Scenario: Always ask
- **WHEN** the allowance's ask-above share is 0 and fetching fixtures costs 5 calls
- **THEN** it asks

### Requirement: The choices offered
An offer SHALL list the person's choices, each with its cost and whether it's affordable (`affordable`): all of it (only when it fits),
what fits (as much as fits: a plan's parts in order, optional last, cut down where they can be), only the important
parts (a plan without its optional work, when that fits) and not now (with when the limit starts again).

Checked by: `OfferTest`

#### Scenario: All of it, or not now
- **WHEN** 902 calls are left and following a match is learnt to cost about 132 calls
- **THEN** the choices are "about 132 calls · 902 remaining" and "Not now: starts again at 00:00 UTC"

#### Scenario: What fits
- **WHEN** 320 calls are left, optional work stops at 300, and last season's results are up to 40 pages at 1 call each
- **THEN** it asks, saying "up to 40 calls needed, 20 remaining for optional work", the choices are "20 of the 40 · 20 calls" and
  "Not now: starts again at 00:00 UTC", and all 40 isn't offered

#### Scenario: What fits of a plan
- **WHEN** 902 calls are left for normal work and a plan has fixtures (600 calls) and squads (up to 500 at 1 call each)
- **THEN** the choices are "902 calls · squads 302 of the 500" (fixtures and 302 squads) and "Not now", and all of it isn't offered

#### Scenario: Only the important parts
- **WHEN** 320 calls are left and a plan has fixtures (5 calls), following a match (about 132) and last season's results (40, optional)
- **THEN** the choices are "Only the important parts: 137 calls" (fixtures and the match) and "Not now"

### Requirement: Nothing held by an offer
An offer SHALL hold nothing aside: the chosen work SHALL be checked again when it runs.

Checked by: `OfferTest`

#### Scenario: A stale offer
- **WHEN** an offer said 132 calls fit, then other work spent all but 100, and the person chooses all of it
- **THEN** the run is refused before anything is sent: "132 calls needed, 100 remaining"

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
With Actuator, `GET /actuator/steward/{api}/{action}` SHALL answer the calls of the app's `Calls` bean for that action
on that API, and a 404 when there's none. It SHALL be read-only and exposed only as the `steward` endpoint is.

Checked by: `CallsTest`, `StewardAutoConfigurationTest`

#### Scenario: Declared
- **WHEN** an app has a `Calls` bean for "squads" on "goal-api"
- **THEN** `/actuator/steward/goal-api/squads` answers its calls

#### Scenario: Not declared
- **WHEN** `/actuator/steward/goal-api/highlights` is asked and there's no list of calls for it
- **THEN** the answer is 404

### Requirement: Individual or pooled
An allowance SHALL be `INDIVIDUAL` (the default, as before) or `POOLED`, from `StewardAllowance.mode()` or
`steward.allowances.<name>.mode`, and its usage answer SHALL say which.

Checked by: `PooledTest`

#### Scenario: Default
- **WHEN** an allowance declares no mode
- **THEN** it's INDIVIDUAL and Steward behaves as in 0.4

#### Scenario: Pooled in config
- **WHEN** `steward.allowances.goal-api.mode: pooled`
- **THEN** `now("goal-api").mode()` is POOLED

### Requirement: Who a call is for
Inside `Steward.as(user, work)`, every guarded call SHALL count towards the pool and towards that user; outside any
`as`, a call SHALL count towards the pool only.

Checked by: `PooledTest`

#### Scenario: Shared work
- **WHEN** a scheduled refresh spends 60 calls outside any `as`, then Anna spends 5 inside `as("anna")`
- **THEN** the pool has spent 65 and Anna 5

### Requirement: Per-user limit
A pooled allowance MAY have a per-user limit with its own period. Inside `as(user)`, what's available SHALL be the
smaller of what's left of the user's limit and what the pool can give at the work's priority; a refusal SHALL say
whether the user's share or the pool ran out.

Checked by: `PooledTest`

#### Scenario: The share runs out
- **WHEN** Ben has a limit of 50 a day, has spent 50, and the pool has 60,000 remaining
- **THEN** his next call is refused: "Your share: 50 of 50 calls used today, resets 00:00 UTC"

#### Scenario: The pool runs out first
- **WHEN** Anna has 10 remaining of her 50 and the pool can give 6
- **THEN** 6 is available to her, and an offer for 10 offers What Fits for 6

### Requirement: Reservations
An action class marked `@Held` SHALL hold its likely cost while it runs; other work SHALL NOT be able to spend
what's held, the run SHALL spend from its hold, and what's left of it SHALL be released when the run ends.

Checked by: `HoldsTest`, `ActionInfoTest`

#### Scenario: Two games, credits for one
- **WHEN** 100 credits are available, game 1 (reserved, likely 100) is running, and game 2 asks for 100
- **THEN** game 2 is offered What Fits or Not Now, and game 1 keeps its 100 until it ends

#### Scenario: Released at the end
- **WHEN** game 1 held 100 and spent 80
- **THEN** 20 is available again once it ends

### Requirement: Usage level
An estimate's `level(bands)`, given the app's bands (runs per period: low at or above one number, medium at or above another),
SHALL answer LOW, MEDIUM or HIGH for one run's cost, how many runs a period's allowance covers, and a line saying so. A run that
costs nothing SHALL be NONE. It SHALL also say how many more runs fit in what's left now, its reserve kept.

Checked by: `LevelsTest`

#### Scenario: Left now
- **WHEN** GOAL API has 950 of 1,000 left today and a followed match costs 180
- **THEN** the level says 5 a day and 5 more now; with 300 left, 1 more

#### Scenario: High
- **WHEN** The Odds API gives 500 credits a month, a followed match costs 23, and the bands are 60 and 25
- **THEN** the level is HIGH, 21 runs, "about 21 a month at 23 credits each"

#### Scenario: Low
- **WHEN** GOAL API gives 1,000 calls a day, a followed match costs 96, and the bands are 10 and 5
- **THEN** the level is LOW, 10 runs

### Requirement: Runs out early
When at least a tenth of the period has gone and what's left would run out before the reset at the rate spent so far,
the allowance's warnings SHALL include a forecast saying when, marked not certain.

Checked by: `ForecastTest`

#### Scenario: Heading for empty
- **WHEN** a 1,000-a-month allowance has spent 600 by the 10th of a 30-day month
- **THEN** a warning says "At this rate it runs out around 17 Nov, 13 days before it resets."

#### Scenario: Lasting
- **WHEN** it has spent 200 by the 10th
- **THEN** there's no such warning and the forecast's `runsOutAt` is null

### Requirement: Keeps running out
At the end of each period Steward SHALL record what was spent, what was refused and when it first ran out; when it ran
out in 3 or more of the last 7 periods, the warnings SHALL say how often, about when, and how much a period would cover
what was asked for.

Checked by: `HistoryTest`

#### Scenario: Four of seven days
- **WHEN** a 1,000-a-day allowance ran out around 18:10 on 4 of the last 7 days, with 1,000 spent and about 350 refused
  each of those days
- **THEN** a warning says "Ran out on 4 of the last 7 days (around 18:10): about 1,400 calls a day would cover what was
  asked for."

### Requirement: Every option in configuration
An allowance under `steward.allowances` SHALL be able to set every option a `StewardAllowance` bean can, with the same
defaults, except a usage check that needs something from outside configuration (such as a key kept in the app's
database). A wrong value SHALL stop the app at start-up, naming the setting and its choices.

Checked by: `ConfiguredAllowancesTest`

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

#### Scenario: The old names are gone
- **WHEN** an app written for 0.11 calls `now("scores-api").left()`
- **THEN** it no longer compiles: `balance("scores-api").remaining()` gives the same 952

### Requirement: Jobs
Work SHALL be passed to Steward as a job: an action instance with how many times (`times(n)`) or a frequency over a
span (`every(d).over(span)`). An action instance on its own SHALL count as once. `run` and `level` SHALL take a job.

Checked by: `JobsTest`

#### Scenario: Repeated work
- **WHEN** the app runs `new LiveMatch().every(Duration.ofSeconds(120)).over(Duration.ofHours(2))`
- **THEN** the count is 60 (span ÷ frequency, rounded down, at least 1)

#### Scenario: Not a job
- **WHEN** the app passes `times(-1)`, `every(Duration.ZERO)` or `over(Duration.ZERO)`
- **THEN** it's refused with an `IllegalArgumentException`

### Requirement: Plans of jobs
Work SHALL be estimated or confirmed through a plan: `steward.plan()`, then `add(job)` and `afterTheReset(job)` any
number of times, read with `estimate()`, the same `Estimate` as `steward.estimate(work)` (which is a plan of one). The plan's allowance SHALL be its jobs' allowance.

Checked by: `JobsTest`

#### Scenario: One job
- **WHEN** "fixtures" costs 1 each and the plan is `add(new Fixtures().times(5))` with 902 calls to spend
- **THEN** `estimate()` reads "5 calls · 902 remaining · fits 180 times"

#### Scenario: Several jobs
- **WHEN** the plan adds `new Fixtures().times(5)` and `new LiveMatch().every(Duration.ofSeconds(120)).over(Duration.ofHours(2))` (2 each), with 902 to spend
- **THEN** `estimate()` reads "125 calls · fits · 777 to spare"

#### Scenario: Once
- **WHEN** "daily sync" costs 3 and the plan is `add(new DailySync())`
- **THEN** `estimate()` reads "3 calls · 902 remaining · fits 300 times"

#### Scenario: How many more fit
- **WHEN** the plan is one live match that has cost about 81 calls every 120 s, with 659 to spend
- **THEN** `estimate()` has `cost` 81, `remaining` 659, `affordable` true, `howMany` 8, and reads "about 81 calls · 659 remaining · fits 8 times"

#### Scenario: Doesn't fit
- **WHEN** the plan is `add(new Backfill().times(1000))` at 1 each with 902 to spend
- **THEN** `estimate()` has `affordable` false and `howMany` 0, and reads "1000 calls needed, 902 remaining until it resets"

#### Scenario: Asking the user
- **WHEN** the plan adds `new Fixtures().times(5)` and is read with `estimate()`
- **THEN** `ask()` is false, and its one choice is All at 5 calls

#### Scenario: Two allowances
- **WHEN** a plan adds a "scores-api" job and then an "odds-api" job
- **THEN** the second is refused with an `IllegalArgumentException`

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
- **WHEN** the plan is `add(new Fixtures().times(5)).all()`
- **THEN** `estimate()` reads "5 calls · 902 remaining · fits 180 times"

#### Scenario: Nothing due
- **WHEN** none of its calls are due
- **THEN** `estimate()` costs 0 and fits

### Requirement: A plan's breakdown
`plan.breakdown()` SHALL give one answer per piece of work, in the order added: for a list of calls, its calls with
the due ones numbered (all of them after `all()`); for a job or an action, its count and cost with no calls; work after
the reset with " after the reset" in its cost line. It SHALL make no calls and hold nothing.

Checked by: `CallsTest`

#### Scenario: Calls and a job
- **WHEN** the plan adds "fixtures" (1 each) listing 3 calls, 2 due, then `new LiveMatch().times(60)` (2 each)
- **THEN** the breakdown is "fixtures": 2 due of 3, "2 calls", the due ones numbered 1 and 2; then "live match": 60 of 60, "120 calls", no calls

#### Scenario: All of them
- **WHEN** the same plan is read after `all()`
- **THEN** "fixtures" is 3 due of 3, "3 calls", numbered 1 to 3

#### Scenario: After the reset
- **WHEN** the plan has `afterTheReset(new Fixtures().times(40))`
- **THEN** its answer's cost reads "40 calls after the reset"

### Requirement: Actions by name
`StewardActions` SHALL hold an app's action classes and calls lists by name, in plain Java, and answer an estimate
for one action and units, an estimate for several as one plan, and an action's calls. Two actions or two calls
lists with one name SHALL fail at start; an unknown name or negative units SHALL be an `IllegalArgumentException`.

Checked by: `ActionsByNameTest`

#### Scenario: One action
- **WHEN** "squads" (up to 1 call each, normal) is asked for 12 units with 900 of 1,000 remaining and 50 spare
- **THEN** `ask` is false and the one choice is All: "up to 12 calls · 850 remaining", affordable

#### Scenario: Two with one name
- **WHEN** two actions named "squads" are given
- **THEN** start fails with "Two actions are named \"squads\""

#### Scenario: Unknown
- **WHEN** "nothing" is asked for
- **THEN** an IllegalArgumentException "No action named \"nothing\" is declared"

### Requirement: One plan, one API
A confirmation for several actions SHALL be one plan, and every action in it SHALL be on the same API.

Checked by: `ActionsByNameTest`

#### Scenario: Fits partly
- **WHEN** a plan of 6 fixtures, 6 results and 75 squads is asked with 110 remaining and 50 spare
- **THEN** `ask` is true, All isn't offered, and What Fits is "60 calls · squads 48 of the 75"

#### Scenario: Two APIs
- **WHEN** a plan has "squads" (scores-api) and "odds" (odds-api)
- **THEN** an IllegalArgumentException "One plan is for one API: odds is odds-api, not scores-api"

### Requirement: The web API
In a Spring Boot servlet app with Spring MVC, Steward SHALL serve, under `steward.web.base-path` (default `/allowances`):
`GET` (every balance), `GET /{resource}`, `GET /{resource}/level`,
`GET /actions/{action}/estimate`, `POST /estimate` and `GET /actions/{action}/calls`. They SHALL make no API
calls and spend or hold nothing.

Checked by: `StewardWebControllerTest`

#### Scenario: Balance
- **WHEN** `GET /allowances/scores-api` with 900 of 1,000 remaining
- **THEN** 200 with `remaining` 900 and `limit` 1000

#### Scenario: Level
- **WHEN** `GET /allowances/odds-api/level?each=23&low=60&medium=25` on 500 credits a month
- **THEN** HIGH, 21 runs, "about 21 a month at 23 credits each"

#### Scenario: No calls list
- **WHEN** `GET /allowances/actions/highlights/calls` and "highlights" has none
- **THEN** a 404 whose `detail` says "\"highlights\" has no calls list"

#### Scenario: Another base path
- **WHEN** `steward.web.base-path: /api/allowances`
- **THEN** `GET /api/allowances` answers and `GET /allowances` is a 404

### Requirement: Web API errors
The web API's errors SHALL be ProblemDetail: an unknown action or API 400, an action with no calls list 404.

Checked by: `StewardWebControllerTest`

#### Scenario: Unknown action
- **WHEN** `GET /allowances/actions/nothing/confirmation?units=1`
- **THEN** a 400 whose `detail` names "nothing"

### Requirement: The web API can be off
With `steward.web.enabled: false`, or in a plain-Java or non-web app, Steward SHALL register no controller and load no
web class.

Checked by: `StewardWebControllerTest` (off), `NoSpringTest` (plain Java)

#### Scenario: Off
- **WHEN** `steward.web.enabled: false`
- **THEN** there is no `StewardWebController` bean and `GET /allowances` is a 404

### Requirement: Actions as classes
A class implementing `StewardAction` SHALL be an action named after its class in kebab case; with `@Spends` and a cost
(`@Cost`, or `cost()`) it SHALL be priced, confirmed and run against that API at that cost; one without SHALL cost
nothing and SHALL be refused by `run`.

Checked by: `TypedActionsTest`

#### Scenario: Costed
- **WHEN** `@Spends("scores-api") @Cost(2) record LiveRefresh(long game, String league)` is run with 900 of 1,000 remaining and its work spends 2 calls
- **THEN** 898 remain, its plan's estimate is 2, and its name is "live-refresh"

#### Scenario: Free
- **WHEN** `record GameFinished(String league, long game, List<Long> team)` is published
- **THEN** nothing is spent, and running it is refused with "GameFinished costs nothing"

### Requirement: Stale on an action
An endpoint with `@Stale(on = A.class)` SHALL become due for the calls whose parameters match an action of class `A`
that happened (published, or run to the end) after they were fetched, matched by name; a field holding several values
SHALL match each; an action with no fields SHALL match every call. It SHALL stay due across a restart.

Checked by: `StaleOnTest`

#### Scenario: One league
- **WHEN** `results(league)` was fetched for PL and ELC and `GameFinished("PL", 5512, [64, 65])` is published
- **THEN** `results("PL")` is due and `results("ELC")` is not: "waiting for GameFinished"

#### Scenario: Both teams
- **WHEN** `squad(team)` was fetched for 64, 65 and 66 and that `GameFinished` is published
- **THEN** reading all three fetches 64 and 65 only

#### Scenario: Over a restart
- **WHEN** it is published, the app restarts with the database store, and `results("PL")` is read
- **THEN** it is fetched

### Requirement: Fetched straight away
An endpoint with `@Stale(on = A.class, now = true)` SHALL have its matching calls fetched when `A` happens, each
checked like any call; what's refused SHALL stay due, with a warning.

Checked by: `StaleOnTest`

#### Scenario: Now
- **WHEN** `stats(game)` has `@Stale(on = LiveRefresh.class, now = true)` and `LiveRefresh(42, "PL")` is run with 900 remaining
- **THEN** `stats(42)` is fetched once and 899 remain

#### Scenario: Left for later
- **WHEN** `scorers(league)` has `now = true` on `GameFinished`, and it is published with 50 remaining, all kept spare
- **THEN** nothing is fetched and Steward warns "OnActionsApi.scorers(PL) left for later: …"

### Requirement: Estimates include what an action sets off
An estimate or confirmation of an action SHALL include the calls its `now = true` endpoints would make; a free action
that sets off fetches SHALL have that cost; endpoints that only go stale SHALL add nothing.

Checked by: `ChainedCostsTest`

#### Scenario: Free but not free
- **WHEN** `scorers` (1 call) has `now = true` on `GameFinished` and `results`, `squad` and `table` only go stale
- **THEN** the estimate of `GameFinished("PL", 5512, [64, 65])` is 1 call

#### Scenario: Costed plus what it sets off
- **WHEN** `stats(game)` (1 call) has `now = true` on `LiveRefresh` (2 calls)
- **THEN** the estimate of `LiveRefresh(42, "PL")` is 3 calls

### Requirement: Actions checked at start
An action class named by `@Stale(on)` whose fields fill none of the endpoint's parameters SHALL fail the start, naming
the endpoint and the class.

Checked by: `StaleOnTest`

#### Scenario: Wrong fields
- **WHEN** `fixtures(league)` has `@Stale(on = OrderShipped.class)` and `OrderShipped` has only `orderId`
- **THEN** start fails with "Wrong.fixtures: OrderShipped has no field named like its parameters (league)"

### Requirement: Spring events
In Spring Boot, publishing a `StewardAction` as a Spring event SHALL do what `steward.publish` does.

Checked by: `StaleOnTest`

#### Scenario: Published
- **WHEN** the app calls `publisher.publishEvent(new GameFinished("PL", 5512, List.of(64L)))`
- **THEN** `results("PL")` is due

### Requirement: Calls lists in the app's words
With `@Describe(what, why, group, notDue)`, a call SHALL read as its values' names and `what`, with `why`, grouped by
the `group` parameter's value as `CallNames.group` names it; names come from a `CallNames`, else the values. A call not
due SHALL say why: `notDue` if given, else Steward's reason.

Checked by: `DescribeTest`

#### Scenario: Results
- **WHEN** `results(league)` has `@Describe(what = "results", why = "scores for form and the model", group = "league")`, `CallNames` gives "Premier League" for PL, and `@Stale(on = GameFinished.class)` with nothing published since its fetch
- **THEN** its call reads "Premier League · results", why "scores for form and the model", group "Premier League", not due: "waiting for GameFinished"

#### Scenario: By age
- **WHEN** `table(league)` has `@Stale(after = "6h")` and was fetched 2 hours ago
- **THEN** it isn't due: "fetched 2 h ago"

#### Scenario: The app's groups and words
- **WHEN** `squad(team)` has `@Describe(what = "squad", group = "team", notDue = "saved after their last game")` and `CallNames` groups team 64 as "Playing Sat 20 Dec"
- **THEN** its call reads "Brentford · squad" under "Playing Sat 20 Dec", not due: "saved after their last game"

### Requirement: Actions in the web API by class
The web API SHALL answer `/actions/{name}/estimate` for an action class by its kebab-case name, building it from
query parameters by field name; a missing field SHALL be a 400 naming it.

Checked by: `StewardWebControllerTest`

#### Scenario: Live refresh
- **WHEN** `GET /steward/actions/live-refresh/estimate?game=42&league=PL` with 900 remaining, 50 kept spare
- **THEN** 200 with the choice "3 calls · fits · 847 to spare" (2 + the stats it sets off)

#### Scenario: Missing field
- **WHEN** `GET /steward/actions/live-refresh/estimate?game=42`
- **THEN** a 400 whose `detail` is "live-refresh needs league"

### Requirement: The app's own last fetch carried over
`endpoints.call(method, values...).fetchedBefore(at)` SHALL note a call as fetched at that time only if Steward has no
fetch for it yet, so an app moving onto endpoints doesn't fetch everything again; it SHALL make no call.

Checked by: `StaleOnTest`

#### Scenario: An hour ago
- **WHEN** `table("PL")` (`@Stale(after = "6h")`) is noted as fetched an hour ago, then again as two days ago
- **THEN** reading it fetches nothing: the first time counts, and no call is made

### Requirement: Calls named by writing them
`endpoints.calls`, `read`, `evict` and `fetched` SHALL also take an endpoint's interface and a call written on a
stand-in that only records it, for any number of parameters; writing no call SHALL be refused.

Checked by: `WrittenCallsTest`

#### Scenario: Four parameters
- **WHEN** `endpoints.calls(Odds.class, o -> o.eventOdds(null, null, null, null))` is planned for 2 games of 2 markets each
- **THEN** the estimate is 4 calls

### Requirement: @ForEach items fill parameters by name
`@ForEach` SHALL take each value that is a record as filling the endpoint's parameters of the same names, and a plain
value as filling `param`, or, without `param`, the one parameter not filled otherwise.

Checked by: `WrittenCallsTest`

#### Scenario: Games
- **WHEN** `@ForEach(Games.class)` lists `Game("soccer_epl", "e1")` and `Game("soccer_efl_champ", "e2")` for `eventOdds(sport, event, markets, bookmaker)`
- **THEN** a plan makes `eventOdds("soccer_epl", "e1", …)` and `eventOdds("soccer_efl_champ", "e2", …)`

#### Scenario: Plain values
- **WHEN** `@ForEach(Leagues.class)` lists "PL" and "ELC" for `table(String league)`
- **THEN** a plan makes `table("PL")` and `table("ELC")`

### Requirement: Endpoints from any annotated interface
An interface marked as spending an allowance (`@Spends`), implemented by the app's own class, SHALL be wrapped as an
HTTP interface's client is: each method an endpoint, with any number of parameters, its annotations read the same way
(`@Cost`, `@CostEach`, `@RunsAt`, `@Stale(after)`, `@SaveWith`, `@Pages`, `@ForEach`, `@With`, `@StepByStep`), its
calls checked, counted, saved and noted, read and planned.

Checked by: `AnnotatedCallsTest`

#### Scenario: Called through the app's class
- **WHEN** `ScoresCalls.odds("ev-1", [h2h, totals], [uk])` has `@Cost(1)` with `@CostEach` markets and regions, and 902 are left
- **THEN** the app's class is called once, 900 are left, and the fetch log notes `ScoresCalls.odds(ev-1, h2h+totals, uk)`

#### Scenario: Another market
- **WHEN** it's read again within its `@Stale(after)` with the markets [h2h]
- **THEN** it's due, as a different call

#### Scenario: A plan
- **WHEN** `fixtures` is `@ForEach` league in [PL, ELC, FAC], stale after 6h, and PL was fetched just now
- **THEN** `steward.plan().add(endpoints.calls(ScoresCalls::fixtures)).estimate()` counts 2 calls

#### Scenario: Without Spring Boot
- **WHEN** `endpoints.register(ScoresCalls.class, sdk)` is given an interface marked `@Spends("scores-api")`
- **THEN** its calls are counted for scores-api, the allowance read from the mark

#### Scenario: Not marked
- **WHEN** `endpoints.register(Unmarked.class, client)` is given an interface without `@Spends`
- **THEN** it throws "Unmarked isn't marked @Spends: mark it, or name its allowance: register(api, client, "scores-api")"

#### Scenario: In Spring Boot
- **WHEN** a bean implements an interface marked `@Spends("scores-api")`
- **THEN** the bean the app is given is Steward's, and its calls are counted for scores-api

### Requirement: Every way the docs show
Each of the three ways to define endpoints (an HTTP interface, a Java HttpClient, a vendor's SDK) SHALL work as the
docs show it, both in Spring Boot and without it; without Spring Boot, the Java HttpClient and SDK ways SHALL need
only Steward and spring-tx, not Spring Boot or Spring's web library.

Checked by: `EndpointsAutoConfigurationTest`, `EndpointsTest`, `HttpClientCallsTest`, `AnnotatedCallsTest`, `NoWebTest`

#### Scenario: Java HttpClient, without Spring Boot
- **WHEN** `endpoints.register(ScoresCalls.class, new HttpScoresCalls(new AllowanceHttpClient(…), url))` is called for PL and the API says 587 remaining
- **THEN** one request is sent, 587 are remaining (not 586: counted once), PL is saved, and ELC and FAC are still due

#### Scenario: Java HttpClient, in Spring Boot
- **WHEN** the same class is a `@Bean` and the API says nothing of its count
- **THEN** the bean the app is given is Steward's, one request is sent, and 1 is spent

#### Scenario: Without Spring's web library
- **WHEN** an app with only Steward and spring-tx registers its SDK class for an interface marked `@Spends("scores-api")` and calls it for PL
- **THEN** 999 are remaining, the SDK was called once, PL is saved and ELC is due

### Requirement: Counted once
A call made through a guard (Steward's wrapped `HttpClient` or `RestClient`) SHALL be counted there, from the API's
headers; a call no guard saw SHALL be counted at its cost, or from what `@CountFrom` says the API's count is.

Checked by: `AnnotatedCallsTest`

#### Scenario: Through a wrapped client
- **WHEN** the app's class sends the request through Steward's wrapped client
- **THEN** 901 are left after one call, not 900

#### Scenario: What an SDK shows
- **WHEN** a call declared at 1 returns a result whose usage says 587 remaining, after 590 before it
- **THEN** 587 are left, and after 3 such calls a warning says it costs about 3, not 1

### Requirement: Rules by method name
A `stale-after` rule SHALL match an endpoint with no path by its name (`call: ScoresCalls.odds`), overriding its own.

Checked by: `AnnotatedCallsTest`

#### Scenario: Overridden in configuration
- **WHEN** `fixtures` has `@Stale(after = "1h")`, a rule says `call: ScoresCalls.fixtures` is stale after 6h, and PL was fetched at 10:00
- **THEN** at 12:00 a read of PL doesn't call

### Requirement: A one-off call
A call that isn't defined SHALL be checked before it runs and counted after, at its cost and priority (`.priority(p)`, else the caller's); one whose cost
is known only from its response SHALL be checked at its most and counted at what the response says. One that throws
SHALL spend nothing. It SHALL be made with `steward.spend(resource)`.

Checked by: `HandCallsTest`

#### Scenario: Plain
- **WHEN** `steward.spend("scores-api").run(() -> sdk.fixtures("PL"))` runs with 902 left
- **THEN** 901 are left

#### Scenario: Nothing for an empty one
- **WHEN** a call is at most 100, counted as 0 when its list is empty, and the SDK returns an empty list
- **THEN** it's checked against 100 before it runs, and nothing is counted

#### Scenario: Its own priority
- **WHEN** `steward.spend("scores-api").priority(OPTIONAL).run(...)` runs with 250 of 1,000 left (under the 30% floor)
- **THEN** it is refused before it runs

### Requirement: Endpoints from HTTP interfaces
An HTTP service interface registered in a group named like an allowance SHALL be that allowance's endpoints: its
calls checked, paced and counted as any `RestClient` call is. Outside Spring Boot, `endpoints.register(...)` SHALL
register one built by hand.

Checked by: `EndpointsTest`

#### Scenario: Registered
- **WHEN** `ScoresApi` is registered with `@ImportHttpServices(group = "scores-api")` and 902 calls remain
- **THEN** `scoresApi.fixtures("PL")` is checked, sent and counted, and 901 remain

#### Scenario: Not an allowance
- **WHEN** a group is named "maps-api" and no allowance has that name
- **THEN** Steward leaves its client alone

#### Scenario: By hand
- **WHEN** a plain Java app builds `ScoresApi` with `HttpServiceProxyFactory` and calls `endpoints.register(ScoresApi.class, api, "scores-api")`
- **THEN** `endpoints.calls(ScoresApi::fixtures)` lists its calls as in Spring Boot

### Requirement: Each call's values
`@ForEach(Values class)` SHALL make one call per value, and `@With(param, Value class)` SHALL fill a parameter the same
for every call. Values SHALL be read each time they're needed.

Checked by: `EndpointsTest`

#### Scenario: One per league
- **WHEN** `fixtures(String league)` has `@ForEach(Leagues.class)` and the settings tick PL, ELC and FAC
- **THEN** its calls are `fixtures(PL)`, `fixtures(ELC)` and `fixtures(FAC)`

#### Scenario: A setting changes
- **WHEN** the settings then tick only PL
- **THEN** its calls are `fixtures(PL)` alone

#### Scenario: The same for every call
- **WHEN** `extraMarkets` has `@With(param = "markets", value = TickedMarkets.class)` and 3 markets are ticked
- **THEN** each of its calls carries those 3 markets

### Requirement: Values not known yet
When `@ForEach`'s class gives no values and an `atMost`, an estimate SHALL count `atMost`, worded "up to", at its most;
with `after`, a plan SHALL make that call first and then list the real values.

Checked by: `EndpointsTest`, `EndpointPlansTest`

#### Scenario: Squads before fixtures
- **WHEN** no fixtures are saved, `squad`'s values class gives `atMost` 92, and `after = "fixtures"`
- **THEN** its estimate reads "up to 92 calls", and its breakdown says "list known after fixtures"

#### Scenario: Known after the run
- **WHEN** that plan runs and the saved fixtures name 44 teams
- **THEN** fixtures are fetched first and 44 squad calls are made, not 92

### Requirement: Pages
`@Pages(param, atMost, until, expect)` SHALL call pages from 1 while the `until` class says it isn't the last and the
limit isn't reached, saving and counting each; an estimate SHALL count what the `expect` class says the call takes (at
most `atMost`), else what it has learnt, else `atMost` as "up to".

Checked by: `EndpointsTest`, `ExpectedPagesTest`

#### Scenario: Three of five pages
- **WHEN** `results` has `@Pages(param = "page", atMost = 5, until = LastPage.class)`, which is true when the page equals the total, and PL has 3 pages
- **THEN** pages 1, 2 and 3 are called, saved and counted, and page 4 isn't

#### Scenario: Learnt
- **WHEN** 3 fetches of `results(PL)` took 3, 3 and 4 pages
- **THEN** its estimate reads "4 calls" (the average, rounded up), not "up to 5 calls"

#### Scenario: Expected by the app
- **WHEN** `expect` says PL's season is saved (1 page) and says nothing for ELC
- **THEN** the calls list has 1 call for PL and 5 for ELC, and reads "up to 6 calls"; with both saved, "2 calls"

### Requirement: A call's cost
A call SHALL cost its `@Cost` (on the method, else on the interface) times the items of each `@CostEach` parameter,
else what its endpoint has been learnt to cost from the API's headers, else 1; and Steward SHALL warn when the declared
cost and the headers disagree by more than a third.

Checked by: `EndpointsTest`

#### Scenario: From its arguments
- **WHEN** `extraMarkets(@CostEach List<String> markets, @CostEach List<String> regions)` has `@Cost(1)` and is called with 4 markets and 1 region
- **THEN** its estimate is "4 credits"

#### Scenario: Comma-separated
- **WHEN** `odds(String sport, @CostEach String markets, …)` is called with "h2h,totals"
- **THEN** it costs 2 credits

#### Scenario: On the interface
- **WHEN** `GoalEndpoints` has `@Cost(1)` and `squad` has none
- **THEN** each squad call is estimated at 1 call

#### Scenario: Learnt
- **WHEN** `squad` has no `@Cost` anywhere and the API's remaining count fell by 2 on each of its last 3 calls
- **THEN** each squad call is estimated at 2 calls

#### Scenario: Disagrees
- **WHEN** `extraMarkets` says 4 credits and the API's headers say 8 on 3 calls
- **THEN** a warning reads "Possibly \"extraMarkets\" costs about 8 credits, not 4 as its @Cost says."

### Requirement: Due from the fetch log
Steward SHALL log when each call was last fetched and saved, and a call SHALL be due when it has never been, or longer
ago than it goes stale, or its `has` says the data is missing. Parameters named like keys SHALL never be logged.

Checked by: `FetchLogTest`

#### Scenario: Fresh and stale
- **WHEN** `/fixtures/**` is stale after 6h, and at 10:00 `fixtures(PL)` was fetched at 08:00 and `fixtures(ELC)` at 03:00
- **THEN** PL isn't due and ELC is

#### Scenario: Data gone
- **WHEN** `fixtures(PL)` was fetched at 08:00 but its `has` check says false
- **THEN** PL is due

#### Scenario: No key logged
- **WHEN** `odds(sport=soccer_epl, apiKey=…)` is fetched
- **THEN** its log entry's arguments are `sport=soccer_epl`

### Requirement: When a call goes stale
When a call goes stale SHALL be, in order: a read's own staleness, a `StalenessPolicy`, the allowance's `fetch`
rule for its path (configuration overrides code), the method's `@Stale(after)`; with none, it SHALL always be due. An
`after` that isn't a duration or `forever` SHALL stop the start.

Checked by: `EndpointsTest`

#### Scenario: On the method
- **WHEN** `squad` has `@Stale(after = "1d")`, no rule matches `/teams/*/squad`, and squad 1 was fetched at 10:00
- **THEN** at 09:00 the next day it isn't due, and at 11:00 it is

#### Scenario: A rule overrides the method
- **WHEN** `fixtures` has `@Stale(after = "1h")` and the allowance has `/fixtures/**` stale after 6h, and PL was fetched at 10:00
- **THEN** at 12:00 PL isn't due

#### Scenario: Not a duration
- **WHEN** a method has `@Stale(after = "often")`
- **THEN** the start stops: "BadStaleness.fixtures: @Stale(after) is a duration (6h, 30m, 1d) or forever, not often"

### Requirement: How important a call is
An endpoint's calls SHALL run at its `@RunsAt`; without one, at its caller's (`Steward.at`), else NORMAL.

Checked by: `EndpointsTest`

#### Scenario: The caller's priority
- **WHEN** 200 of 950 are left (under the 30% floor) and `odds`, which has no `@RunsAt`, is called inside
  `Steward.at(Priority.OPTIONAL, ...)`
- **THEN** the call is refused before it's sent

### Requirement: Saved with the fetch
After a successful call of a `@SaveWith` method, Steward SHALL pass the response and the call's arguments to the saver
class and log the fetch in one transaction after the HTTP call; a save that fails SHALL log nothing and leave the call
due.

Checked by: `FetchLogTest`

#### Scenario: Saved
- **WHEN** `fixtures("PL")` has `@SaveWith(FixtureSaver.class)` and returns 10 fixtures
- **THEN** the saver saves all 10 and the fetch is logged

#### Scenario: Save fails
- **WHEN** the saver throws
- **THEN** nothing is logged, PL stays due, and the call is still counted (it was made)

#### Scenario: Called directly
- **WHEN** the app's own code calls `scoresApi.fixtures("PL")`
- **THEN** it's saved and logged as in a plan

### Requirement: Reads
`endpoints.call(method, args).read(reader)` SHALL fetch first only when the call is due and affordable, then run the reader;
when it's due but only the reserve is left, it SHALL run the reader on the saved data within `stale-if-low`, else refuse.

Checked by: `ReadsTest`

#### Scenario: Not due
- **WHEN** PL isn't due
- **THEN** `read(ScoresApi::fixtures, "PL", reader)` makes no call and returns the reader's result

#### Scenario: Due
- **WHEN** ELC is due and 902 calls remain
- **THEN** it's fetched, saved and logged, then the reader runs, and `readWithInfo` says `fetched()` true

#### Scenario: Low
- **WHEN** ELC is due, only the 50 kept spare remain, `stale-if-low` is 24h and ELC was fetched 8 hours ago
- **THEN** the reader runs with no call, and `readWithInfo` says `stale()` true and `age()` 8h

### Requirement: Overriding due
Inside `StewardEndpoints.refetch` a read SHALL fetch whatever its age; inside `StewardEndpoints.savedOnly` it SHALL never fetch;
`endpoints.evict(method, args)` SHALL make a call due; a read's own staleness and a `StalenessPolicy` SHALL replace the rule.

Checked by: `ReadsTest`

#### Scenario: A Refresh button
- **WHEN** PL was fetched 10 minutes ago and a read runs inside `StewardEndpoints.refetch`
- **THEN** PL is fetched, saved and logged

#### Scenario: Offline
- **WHEN** ELC is due and a read runs inside `StewardEndpoints.savedOnly`
- **THEN** no call is made and the reader runs on what's saved

#### Scenario: Match day
- **WHEN** a read of PL asks for stale after 10 minutes and PL was fetched 2 hours ago
- **THEN** PL is due

### Requirement: Plans from endpoints
`endpoints.calls(method)` SHALL be work a plan takes: its due calls counted (all of them after `all()`), listed by
`breakdown()` with each call's state, and returned by `due()`; `forEach(param, items).times(n)` SHALL be n calls per item.

Checked by: `EndpointPlansTest`

#### Scenario: Due ones
- **WHEN** 3 leagues and 44 teams are known, 2 fixtures calls and 14 squad calls are due, at 1 call each, with 902 remaining
- **THEN** a plan of `calls(ScoresApi::fixtures)` and `calls(ScoresApi::squad)` reads "16 calls · fits · 886 to spare"

#### Scenario: From fresh
- **WHEN** the same plan is read after `all()`
- **THEN** it reads "47 calls · fits · 855 to spare"

#### Scenario: Bet windows
- **WHEN** 2 games are followed, with 3 windows each, and a window costs 4 credits
- **THEN** `calls(OddsApi::betWindow).forEach("eventId", games).times(3)` is 6 calls, "24 credits"

### Requirement: Running a plan
`plan.run()` SHALL check the plan as `estimate()` does, then make each due call through the interface (so its saver
runs), in `after` order; all-or-nothing unless the endpoint is `@StepByStep`, which SHALL stop where the allowance
can't take the next call and say so.

Checked by: `EndpointPlansTest`

#### Scenario: Only what's due
- **WHEN** PL isn't due and ELC and FAC are
- **THEN** `run()` calls ELC and FAC, each saved and logged, and not PL

#### Scenario: Step by step
- **WHEN** 44 squad calls are due, `squad` is `@StepByStep` and 30 calls can be spent
- **THEN** 30 squads are fetched and the run says "Stopped: 1 call needed, 0 remaining until it resets"

### Requirement: Checked at start-up
Steward SHALL check every endpoint at start-up and stop the start, naming the method and what's wrong, for a SpEL
expression that doesn't parse, an `after` that isn't a method or makes a loop, or two overloads with the same number
of parameters; it SHALL warn about a `@SaveWith` method with no `@Stale(after)` or `stale-after` rule.

Checked by: `EndpointsTest`

#### Scenario: A typo
- **WHEN** `fixtures` has `values = "@settings.leages()"`
- **THEN** the start stops: "ScoresApi.fixtures: @ForEach values: no method leages() on bean settings"

### Requirement: Calls outside the interface
Steward SHALL warn about calls through a group's client that aren't any of its interface's methods, and about a
not-due endpoint called directly 10 or more times in a period.

Checked by: `EndpointsTest`

#### Scenario: Re-fetching
- **WHEN** `fixtures(PL)` isn't due and the app's code calls it 12 times today
- **THEN** a warning reads "ScoresApi.fixtures(PL) called 12 times today while fresh: read it from where it's saved"

### Requirement: No code in annotation strings
Steward's annotations SHALL hold only values (numbers, durations, words, method and parameter names, classes); a rule
that runs the app's code SHALL name a class: in Spring Boot the app's bean of that type, else one built with its
dependencies; without it, one registered with `endpoints.use(...)`, else one made with its no-argument constructor. A
named class that can't be had, or an arguments record field that names no parameter, SHALL stop the start.

Checked by: `TypedRulesTest`

#### Scenario: Missing class
- **WHEN** without Spring Boot, `fixtures` has `@ForEach(Unmakeable.class)`, which isn't registered and has no no-argument constructor
- **THEN** the start fails with "Missing.fixtures: names Unmakeable, which isn't registered with endpoints.use(...) and has no no-argument constructor"

#### Scenario: Arguments that don't match
- **WHEN** a saver's arguments record is `record League(String competition)` for `fixtures(String league)`
- **THEN** the start fails with "BadArgs.fixtures: @SaveWith League.competition names no parameter (it has: league)"

### Requirement: Saving from the app's own class
A save registered with `StewardEndpoints.save(...)` while the app's class makes a call SHALL run, with the fetch log's row, in
one transaction after the call returns; a save that fails SHALL log nothing and leave the call due. Outside a Steward
call it SHALL just run.

Checked by: `TypedRulesTest`

#### Scenario: Saved and logged
- **WHEN** `GoalCalls.fixtures("PL")` calls `StewardEndpoints.save(() -> stats.saveFixtures("PL", body))` and returns
- **THEN** the fixtures are saved, `fixtures(PL)` is logged as fetched, and it isn't due for 6 hours

#### Scenario: Save fails
- **WHEN** the registered save throws
- **THEN** nothing is logged, `fixtures(PL)` stays due, and the call is still counted

### Requirement: Written calls keep their values
A calls list named by writing a call (`a -> a.eventOdds(null, null, "btts", "betway")`) SHALL give each call the
values written (null, 0 and false leave a parameter to @ForEach, @With or `forEach`); `forEach(records)` SHALL fill
parameters from fields by name. A label SHALL show only the values that differ. `as(Squads.class)` SHALL list them
under that action, each call at its own cost.

Checked by: `WrittenCallsTest`

#### Scenario: Extra markets for one match
- **WHEN** `eventOdds(null, null, "btts", "betway")` is listed for `Event("soccer_epl", "e9")`, with `@With` bookmaker skybet on the method
- **THEN** one call, `eventOdds(soccer_epl, e9, btts, betway)`, 1 credit

#### Scenario: As an action
- **WHEN** `eventOdds(null, null, "h2h,btts,totals", null)` for 2 games is listed `as(BetWindow.class)` (essential)
- **THEN** its answer is "bet-window" at essential priority, 2 due, each call 3 credits

### Requirement: Calls lists price each call
Each call in a calls list's breakdown SHALL carry its own cost (an endpoint call's, else the action's per unit), and the breakdown's
total SHALL be the sum of the due calls' costs, "up to" kept for an action that is.

Checked by: `CallsPricesTest`

#### Scenario: Calls of different costs
- **WHEN** a match result list has 12 due calls of 2 credits each
- **THEN** each item says 2 and the total reads "24 credits"

#### Scenario: Plain calls
- **WHEN** a list of plain calls for an action of 1 call a unit has 3 due
- **THEN** each item says 1 and the total reads "3 calls", as before

### Requirement: An action priced from its fields
`StewardActions.price(action, units, fields)` and `GET {base}/actions/{action}/price` SHALL answer what an action costs for
those values and units (default 1), as a number and in words, making no calls and holding nothing.

Checked by: `ActionPricesTest`, `StewardWebControllerTest`

#### Scenario: From a field
- **WHEN** `@Spends("odds-api") @Cost(1) record ExtraMarkets(@CostEach String markets)` is priced with `markets=btts,totals`
- **THEN** it answers 2 and "2 credits"

#### Scenario: Worked out, times units
- **WHEN** `record LiveRefresh(boolean commentary)` (2, 3 with commentary) is priced with `commentary=true` and `units=4`
- **THEN** it answers 12 and "12 calls"

#### Scenario: A missing field
- **WHEN** `extra-markets` is priced without `markets`
- **THEN** a 400 naming "markets"

### Requirement: Offers priced from calls lists
A plan part given without units, or an action's estimate asked with `calls=due` or `calls=all`, SHALL be priced from
the action's own calls list: its due calls, or every call with `calls=all`, each at its own cost, "up to" kept; one
with no calls list SHALL be refused naming the action, as SHALL one given both units and calls. Parts given units SHALL
be priced as before.

Checked by: `CallsListOffersTest`, `StewardWebControllerTest`

#### Scenario: Due calls
- **WHEN** `squads` (`@Cost(1) @AtMost`) lists 44 teams, 30 of them due, and a plan has `{"action": "squads"}`
- **THEN** its All choice costs 30 and reads "up to 30 calls"

#### Scenario: Every call
- **WHEN** the same plan part has `"calls": "all"`
- **THEN** it costs 44 and reads "up to 44 calls"

#### Scenario: Calls of different costs
- **WHEN** `odds` lists 6 competitions at 2 credits each and `GET /api/allowances/actions/odds/estimate?calls=due` is asked
- **THEN** All costs 12 credits

#### Scenario: Nothing to count
- **WHEN** `post-match` (no calls list) is in a plan without units
- **THEN** a 400 naming "post-match"

### Requirement: One way to declare work
Work SHALL be declared only as classes implementing `StewardAction`. Steward SHALL give apps no way to make its own description
of an action (`ActionInfo`): no public constructor or factory; it SHALL hand one out read-only (`Job.action()`,
`Plan.Item.action()`, `Calls.action()`, `StewardActions.action(name)`). In Spring Boot, beans of the old record type SHALL no
longer exist to be read.

Checked by: `ActionInfoTest`, `TypedActionsTest`

#### Scenario: Declared as a class
- **WHEN** an app declares `@Spends("goal-api") @Cost(1) @UpTo record Squads() implements StewardAction`
- **THEN** `GET /allowances/actions/squads/confirmation?units=40` with 900 remaining answers "up to 40 calls · 850 remaining"

#### Scenario: Read, not made
- **WHEN** an app reads `new Squads().times(3).action()`
- **THEN** it gets its API "goal-api", name "squads" and "up to", and `ActionInfo` has no public constructor or `of`

### Requirement: Action classes: units, calls lists and cost
An action class SHALL run and be confirmed `units` times (cost × units), SHALL take a calls list
(`Calls.of(Squads.class, …)`), "up to" from `@AtMost`, priority from `@RunsAt`, step by step from `@StepByStep`, and
SHALL hold its likely cost while it runs with `@Held`; one implementing `cost()` SHALL cost what it returns.
`steward.likely(job)` and `most(job)` SHALL say what a job of it is likely to cost and the most lately.

Checked by: `TypedActionsTest`, `ActionInfoTest`

#### Scenario: Units
- **WHEN** `@Spends("goal-api") @Cost(1) @AtMost record Squads()` is estimated with `units` 40 and 900 remaining
- **THEN** the choice reads "up to 40 calls · 850 remaining" (50 kept spare)

#### Scenario: Computed cost
- **WHEN** `record LiveRefresh(int games, boolean commentary)` returns `games * (commentary ? 3 : 2)` and is run for 2 games with commentary
- **THEN** its estimate is 6 calls

#### Scenario: Held while it runs
- **WHEN** `@Spends("odds-api") @StepByStep @Held @AtMost record FollowedGame()` is read
- **THEN** it spends step by step, up to its units, and holds its likely cost while it runs; one without `@Held` holds nothing

#### Scenario: Likely cost of a job
- **WHEN** `@Spends("scores-api") @Cost(2) record Squads()` has no runs yet and `steward.likely(new Squads().times(3))` is asked
- **THEN** it answers 6, and `most` 6

### Requirement: One mark for spending an allowance
`@Spends("goal-api")` SHALL mark an action class (its runs spend that allowance) and an endpoint interface (its calls
count against it); on a bean method `@Spends(value = "trains-api", cost = 2)` SHALL guard each call. `cost` or
`priority` given on a type SHALL stop the start, naming the type.

Checked by: `ActionInfoTest`, `SpendsTest`, `AnnotatedCallsTest`

#### Scenario: Three places, one mark
- **WHEN** `@Spends("goal-api") @Cost(1) record Squads() implements StewardAction`, `@Spends("goal-api") interface GoalEndpoints` and a bean method `@Spends(value = "trains-api", cost = 2)` are used
- **THEN** a Squads run spends goal-api, GoalEndpoints' calls count against goal-api, and each bean call spends 2 of trains-api

#### Scenario: Cost on a type
- **WHEN** `@Spends(value = "goal-api", cost = 2) record Squads() implements StewardAction` is declared
- **THEN** the start fails: "Squads: @Spends cost is for methods; use @Cost (and @RunsAt for a priority)"

### Requirement: One estimate
`steward.estimate(work)`, `steward.estimate(resource, cost)` and `plan.estimate()` SHALL answer one `Estimate`:
whether it's affordable, its cost (likely and most), what remains, how many more fit, its line, the pop-up's choices,
its usage level for given bands, and the timing hints. The web API's estimates SHALL be the same shape, with `usage`.
Its words SHALL read as before ("12 calls · fits · 838 to spare").

Checked by: `EstimateTest`

#### Scenario: One action
- **WHEN** `new Squads().times(12)` (1 call each) is estimated with 900 remaining and 50 kept spare
- **THEN** `affordable()` is true, `cost()` 12, `remaining()` 850, `ask()` false, and `text()` reads "12 calls · 850 remaining · fits 70 times"

#### Scenario: Likely and most
- **WHEN** a live refresh's last runs cost 2, 3 and 3 calls under "every 2 min"
- **THEN** its estimate's `likely()` and `most()` are what Steward has learnt for those settings, `most()` 3

#### Scenario: Not affordable
- **WHEN** `@AtMost record Backfill()` (1 call each) is estimated for 1000 with 950 to spend
- **THEN** `affordable()` is false, `howMany()` 0, `upTo()` true, and `choices()` offer What Fits and Not Now

### Requirement: The public API is listed
Steward's public types and their public methods SHALL be listed in a test, which SHALL fail when one is added or
removed without changing the list.

Checked by: `PublicApiTest`

#### Scenario: Something made public by mistake
- **WHEN** a package-private method of `Plan` is made public
- **THEN** `PublicApiTest` fails naming `Plan` and the method

### Requirement: One handle per call
`endpoints.call(method, values...)` SHALL return a handle for that one call, whose `fetchIfDue()` fetches, saves and
logs it only when it's due and affordable (true if it fetched), and whose `due()` says why it's due ("never fetched",
"8 days old", "GameFinished since it was fetched") or that it isn't.

Checked by: `CallHandleTest`

#### Scenario: Fetch if due
- **WHEN** `squad(64)` has `@Stale(after = "1d")`, was fetched at 10:00, and `call(ScoresApi::squad, 64).fetchIfDue()` runs at 11:00 the next day with 902 calls left
- **THEN** it returns true, 901 are left, and a second `fetchIfDue()` returns false with no call

#### Scenario: Why it's due
- **WHEN** `squad(65)` was never fetched
- **THEN** `call(ScoresApi::squad, 65).due()` is due, "never fetched"

### Requirement: The handle's other verbs
Reading, evicting and carrying over one call SHALL go through its handle only (`read`, `readWithInfo`, `evict`,
`fetchedBefore`); `StewardEndpoints` SHALL have no `read`, `readWithInfo`, `evict` or `fetched` of its own.

Checked by: `CallHandleTest`, `PublicApiTest`

#### Scenario: Same answer either way
- **WHEN** PL isn't due and `call(ScoresApi::fixtures, "PL").read(reader)` runs
- **THEN** it returns the reader's result with no call, and `StewardEndpoints.read` isn't in the public API

### Requirement: Rules given the call
A rule class (`LastPage`, `ExpectedPages`, `Saver`) SHALL be able to take the call (`StewardEndpoints.Args`)
in place of an arguments record, its values read by parameter name; a record SHALL still work. Steward SHALL provide
`LastPage.WhenEmpty` (the page has no items) and `LastPage.WhenShort` (fewer items than a full page, the size from
`@Pages(size)`), finding the items as the response itself when it's a list, else its first list field.

Checked by: `PageRulesTest`

#### Scenario: By name
- **WHEN** `results(league, page)`'s `until` rule is `boolean last(Results r, Args args)` reading `args.arg("league")`, and PL is called
- **THEN** the rule sees "PL", with no record declared

#### Scenario: A short page
- **WHEN** `results` has `@Pages(param = "page", atMost = 5, size = 100, until = LastPage.WhenShort.class)` and PL's pages hold 100, 100 and 37 results
- **THEN** pages 1, 2 and 3 are called, and page 4 isn't

### Requirement: A Steward for tests
`Steward.forTests(allowances)` SHALL be a Steward kept in memory that has heard each API's count (all of its limit
left), so optional work runs as it would in a running app.

Checked by: `ForTestsTest`

#### Scenario: Optional work runs
- **WHEN** `Steward.forTests(scores)` (1,000 a day) runs an optional call
- **THEN** it runs and 999 are left; with `new Steward(...)` and nothing heard it would be refused: "it waits for the API's count after a restart"

### Requirement: The same without Spring
The call handle, rules given the call, `Steward.forTests` and `steward.spend` SHALL work with no Spring class on the
class path, with endpoints registered from Java's `HttpClient` or a vendor SDK's interface.

Checked by: `NoSpringTest`

#### Scenario: A vendor SDK
- **WHEN** a plain Java app registers an SDK interface with `@Stale(after = "6h")` and reads `call(Sdk::fixtures, "PL")` twice
- **THEN** the SDK is called once, with no Spring jar loaded

### Requirement: Hooks for adapters
What a client adapter or a test tells Steward SHALL be on `steward.hooks()`: `check`, `spent`, `said`, `answered`,
`refusedByApi`, `rateLimited`, `pace`, `usage`, `catchUp` and `refusals`. `Steward` itself SHALL have none of them. A
call counted through `spent` or `answered` SHALL not be counted again by the endpoint call or `spend` around it.

Checked by: `HooksTest`, `PublicApiTest`

#### Scenario: The API said
- **WHEN** `steward.hooks().said("scores-api", 52L, 1000L, null)` runs on a 1,000-a-day allowance
- **THEN** `steward.balance("scores-api").remaining()` is 52, and `Steward.said` isn't in the public API

#### Scenario: An adapter's own count
- **WHEN** an endpoint's implementation calls `hooks().spent("scores-api", 1)` for its one call, with 1,000 left
- **THEN** 999 are left: the endpoint call around it doesn't count it again (and the same inside `spend(...).run(...)`)

### Requirement: Due calls as handles
`endpoints.calls(m).due()` and `plan.due()` SHALL return a handle (`EndpointCall`) for each call due now, whose
`args()` gives its values by name; a handle's `fetch()` SHALL fetch it whatever its age. `EndpointCalls` SHALL have no
public `fetch`, `dueArgs`, `waitsFor` or `stepByStep`.

Checked by: `CallHandleTest`, `PublicApiTest`

#### Scenario: Two due
- **WHEN** PL, ELC and FAC are ticked, FAC's fixtures were fetched an hour ago and the rule says 6h
- **THEN** `calls(ScoresApi::fixtures).due()` has two handles, `args().text("league")` "PL" and "ELC", and `fetchIfDue()` on each makes 2 calls; `call(ScoresApi::fixtures, "FAC").fetch()` calls again

### Requirement: Pricing by name
`StewardActions` SHALL price work by name with `estimate(Ask)` and `estimate(List<Ask>)` only, an `Ask` holding the
action's name, units, and optionally its fields, settings or calls list.

Checked by: `ActionsByNameTest`, `StewardWebControllerTest`

#### Scenario: One ask
- **WHEN** `estimate(Ask.of("squads").units(12))` runs with 900 of 1,000 remaining and 50 spare
- **THEN** the one choice reads "up to 12 calls · 850 remaining", affordable

### Requirement: Answers without public constructors
`Estimate`, `Calls.Breakdown` and `Calls.Line` SHALL have no public constructor; Steward's web API and Actuator endpoint
SHALL answer them with the same JSON fields as in 0.14.

Checked by: `AnswersJsonTest`, `PublicApiTest`

#### Scenario: Same JSON
- **WHEN** `GET {base}/actions/squads/estimate?units=12` is asked with 900 of 1,000 remaining
- **THEN** it answers `"affordable": true`, `"cost": 12`, `"text": "up to 12 calls · 850 remaining"` and the other 0.14 fields

### Requirement: A store from get and put
`AllowanceStore.of(AllowanceStore.KeyValue)` SHALL keep Steward's count, runs, periods, shares and fetch log through
the `KeyValue`'s `get`, `put` and `remove` alone, across restarts.

Checked by: `KeyValueStoreTest`

#### Scenario: Over a map
- **WHEN** 3 calls are spent and PL's fixtures fetched over a map, then a new Steward starts over the same map
- **THEN** it has 996 of 1,000 remaining, and PL's fixtures aren't due

### Requirement: A store that keeps no fetch log
Registering endpoints over a store of the app's own that doesn't keep a fetch log SHALL log a warning naming the
store and the API.

Checked by: `KeyValueStoreTest`

#### Scenario: Warned
- **WHEN** `ScoresApi` is registered over a store that implements only `read`, `write`, `recordRun` and `recentRuns`
- **THEN** a warning reads "MyStore keeps no fetch log: every call of scores-api's endpoints is always due"
