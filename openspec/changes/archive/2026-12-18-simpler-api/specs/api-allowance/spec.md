## ADDED Requirements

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

## MODIFIED Requirements

### Requirement: Usage in answers and costs before spending
`Steward.usage` SHALL give an answer's `meta.usage` (spent, left, resetsAt), and `steward.estimate(...)` SHALL say
whether planned work is affordable, in one `Estimate`, for the pop-up that starts it.

Checked by: `StewardTest`, `EstimateTest`

#### Scenario: A pop-up's cost line
- **WHEN** `steward.estimate("scores-api", 12)` is asked with 488 left
- **THEN** it reads "12 calls · 488 remaining · fits 40 times"

### Requirement: Affordable now
An estimate SHALL say whether work is affordable at its priority (`affordable()`), and that it's a good time
(`useItOrLoseIt()`) when half or more is unused and the reset is within a tenth of the period.

Checked by: `PrioritiesTest`

#### Scenario: Before midnight
- **WHEN** 900 of 1,000 are left at 22:30 UTC, with the reset at midnight
- **THEN** `steward.estimate(...)` of a 20-call optional refresh is affordable, and `useItOrLoseIt()` is true

### Requirement: How many more fit
An estimate SHALL say how many more runs of an action fit now at its priority (`howMany()`): what's left divided by a run's cost
(learnt, once there are 3 runs under the same settings; "at least" for an "up to" action, counted at its most).

Checked by: `ActionsTest`

#### Scenario: Watching more
- **WHEN** "live board" runs have cost about 81 calls under "every 2 min" and 707 are left to spend
- **THEN** it reads "about 8 more (81 calls each, 707 remaining)"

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

### Requirement: How important a call is
An endpoint's calls SHALL run at its `@Priority`; without one, at its caller's (`Steward.at`), else NORMAL.

Checked by: `EndpointsTest`

#### Scenario: The caller's priority
- **WHEN** 200 of 950 are left (under the 30% floor) and `odds`, which has no `@Priority`, is called inside
  `Steward.at(Priority.OPTIONAL, ...)`
- **THEN** the call is refused before it's sent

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

### Requirement: Action classes: units, calls lists and cost
An action class SHALL run and be confirmed `units` times (cost × units), SHALL take a calls list
(`Calls.of(Squads.class, …)`), "up to" from `@AtMost`, priority from `@Priority`, step by step from `@StepByStep`, and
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
- **THEN** the start fails: "Squads: @Spends cost is for methods; use @Cost (and @Priority for a priority)"

### Requirement: Endpoints from any annotated interface
An interface marked as spending an allowance (`@Spends`), implemented by the app's own class, SHALL be wrapped as an
HTTP interface's client is: each method an endpoint, with any number of parameters, its annotations read the same way
(`@Cost`, `@CostEach`, `@Priority`, `@StaleAfter`, `@SaveWith`, `@Pages`, `@ForEach`, `@With`, `@StepByStep`), its
calls checked, counted, saved and noted, read and planned.

Checked by: `AnnotatedCallsTest`

#### Scenario: Called through the app's class
- **WHEN** `ScoresCalls.odds("ev-1", [h2h, totals], [uk])` has `@Cost(1)` with `@CostEach` markets and regions, and 902 are left
- **THEN** the app's class is called once, 900 are left, and the fetch log notes `ScoresCalls.odds(ev-1, h2h+totals, uk)`

#### Scenario: Another market
- **WHEN** it's read again within its `@StaleAfter` with the markets [h2h]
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
