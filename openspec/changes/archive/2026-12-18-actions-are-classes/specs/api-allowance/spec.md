## ADDED Requirements

### Requirement: One way to declare work
Work SHALL be declared only as classes implementing `Action`. Steward SHALL give apps no way to make its own description
of an action (`ActionInfo`): no public constructor or factory; it SHALL hand one out read-only (`Job.action()`,
`Plan.Item.action()`, `Calls.action()`, `Actions.action(name)`). In Spring Boot, beans of the old record type SHALL no
longer exist to be read.

Checked by: `ActionInfoTest`, `TypedActionsTest`

#### Scenario: Declared as a class
- **WHEN** an app declares `@Spends("goal-api") @Cost(1) @UpTo record Squads() implements Action`
- **THEN** `GET /allowances/actions/squads/confirmation?units=40` with 900 remaining answers "up to 40 calls · 850 remaining"

#### Scenario: Read, not made
- **WHEN** an app reads `new Squads().times(3).action()`
- **THEN** it gets its API "goal-api", name "squads" and "up to", and `ActionInfo` has no public constructor or `of`

### Requirement: Action classes: units, calls lists and cost
An action class SHALL run and be confirmed `units` times (cost × units), SHALL take a calls list
(`Calls.of(Squads.class, …)`), "up to" from `@UpTo`, priority from `@Importance`, step by step from `@StepByStep`, and
SHALL hold its likely cost while it runs with `@Reserved`; one implementing `cost()` SHALL cost what it returns.
`steward.likely(job)` and `most(job)` SHALL say what a job of it is likely to cost and the most lately.

Checked by: `TypedActionsTest`, `ActionInfoTest`

#### Scenario: Units
- **WHEN** `@Spends("goal-api") @Cost(1) @UpTo record Squads()` is confirmed with `units` 40 and 900 remaining
- **THEN** the choice reads "up to 40 calls · 850 remaining" (50 kept spare)

#### Scenario: Computed cost
- **WHEN** `record LiveRefresh(int games, boolean commentary)` returns `games * (commentary ? 3 : 2)` and is run for 2 games with commentary
- **THEN** its estimate is 6 calls

#### Scenario: Held while it runs
- **WHEN** `@Spends("odds-api") @StepByStep @Reserved @UpTo record FollowedGame()` is read
- **THEN** it spends step by step, up to its units, and holds its likely cost while it runs; one without `@Reserved` holds nothing

#### Scenario: Likely cost of a job
- **WHEN** `@Spends("scores-api") @Cost(2) record Squads()` has no runs yet and `steward.likely(new Squads().times(3))` is asked
- **THEN** it answers 6, and `most` 6

### Requirement: One mark for spending an allowance
`@Spends("goal-api")` SHALL mark an action class (its runs spend that allowance) and an endpoint interface (its calls
count against it); on a bean method `@Spends(value = "trains-api", cost = 2)` SHALL guard each call. `cost` or
`priority` given on a type SHALL stop the start, naming the type.

Checked by: `ActionInfoTest`, `SpendsTest`, `AnnotatedCallsTest`

#### Scenario: Three places, one mark
- **WHEN** `@Spends("goal-api") @Cost(1) record Squads() implements Action`, `@Spends("goal-api") interface GoalEndpoints` and a bean method `@Spends(value = "trains-api", cost = 2)` are used
- **THEN** a Squads run spends goal-api, GoalEndpoints' calls count against goal-api, and each bean call spends 2 of trains-api

#### Scenario: Cost on a type
- **WHEN** `@Spends(value = "goal-api", cost = 2) record Squads() implements Action` is declared
- **THEN** the start fails: "Squads: @Spends cost is for methods; use @Cost (and @Importance for a priority)"

## MODIFIED Requirements

### Requirement: Any method guarded
A Spring bean's method marked `@Spends(value, cost)` (`@Spends("trains-api")` for a cost of 1) SHALL be checked before
each call, at its own priority if it gives one (refused when the allowance can't take it, and paced) and counted after;
a call that throws SHALL spend nothing.

Checked by: `SpendsTest`

#### Scenario: Three calls a day
- **WHEN** a method costing 1 and one costing 2 have been called on an allowance of 3 calls a day
- **THEN** the next call is refused before it runs: "1 call needed, 0 remaining until it resets"

### Requirement: Reservations
An action class marked `@Reserved` SHALL hold its likely cost while it runs; other work SHALL NOT be able to spend
what's held, the run SHALL spend from its hold, and what's left of it SHALL be released when the run ends.

Checked by: `HoldsTest`, `ActionInfoTest`

#### Scenario: Two games, credits for one
- **WHEN** 100 credits are available, game 1 (reserved, likely 100) is running, and game 2 asks for 100
- **THEN** game 2 is offered What Fits or Not Now, and game 1 keeps its 100 until it ends

#### Scenario: Released at the end
- **WHEN** game 1 held 100 and spent 80
- **THEN** 20 is available again once it ends

### Requirement: Actions as classes
A class implementing `Action` SHALL be an action named after its class in kebab case; with `@Spends` and a cost
(`@Cost`, or `cost()`) it SHALL be priced, confirmed and run against that API at that cost; one without SHALL cost
nothing and SHALL be refused by `run`.

Checked by: `TypedActionsTest`

#### Scenario: Costed
- **WHEN** `@Spends("scores-api") @Cost(2) record LiveRefresh(long game, String league)` is run with 900 of 1,000 remaining and its work spends 2 calls
- **THEN** 898 remain, its plan's estimate is 2, and its name is "live-refresh"

#### Scenario: Free
- **WHEN** `record GameFinished(String league, long game, List<Long> team)` is published
- **THEN** nothing is spent, and running it is refused with "GameFinished costs nothing"

### Requirement: Spring events
In Spring Boot, publishing an `Action` as a Spring event SHALL do what `steward.publish` does.

Checked by: `StaleOnTest`

#### Scenario: Published
- **WHEN** the app calls `publisher.publishEvent(new GameFinished("PL", 5512, List.of(64L)))`
- **THEN** `results("PL")` is due

### Requirement: Endpoints from any annotated interface
An interface marked as spending an allowance (`@Spends`), implemented by the app's own class, SHALL be wrapped as an
HTTP interface's client is: each method an endpoint, with any number of parameters, its annotations read the same way
(`@Cost`, `@CostEach`, `@Importance`, `@StaleAfter`, `@SaveWith`, `@Pages`, `@ForEach`, `@With`, `@StepByStep`), its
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
number of times, read with `estimate()` or `confirmation()`. The plan's allowance SHALL be its jobs' allowance.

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
- **THEN** `estimate()` has `cost` 81, `remaining` 659, `fits` true, `howMany` 8, and reads "about 81 calls · 659 remaining · fits 8 times"

#### Scenario: Doesn't fit
- **WHEN** the plan is `add(new Backfill().times(1000))` at 1 each with 902 to spend
- **THEN** `estimate()` has `fits` false and `howMany` 0, and reads "1000 calls needed, 902 remaining until it resets"

#### Scenario: Asking the user
- **WHEN** the plan adds `new Fixtures().times(5)` and is read with `confirmation()`
- **THEN** it doesn't ask, and its one choice is All at 5 calls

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
`Actions` SHALL hold an app's action classes and calls lists by name, in plain Java, and answer a confirmation
for one action and units, a confirmation for several as one plan, and an action's calls. Two actions or two calls
lists with one name SHALL fail at start; an unknown name or negative units SHALL be an `IllegalArgumentException`.

Checked by: `ActionsByNameTest`

#### Scenario: One action
- **WHEN** "squads" (up to 1 call each, normal) is asked for 12 units with 900 of 1,000 remaining and 50 spare
- **THEN** `ask` is false and the one choice is All: "up to 12 calls · 850 remaining", fits

#### Scenario: Two with one name
- **WHEN** two actions named "squads" are given
- **THEN** start fails with "Two actions are named \"squads\""

#### Scenario: Unknown
- **WHEN** "nothing" is asked for
- **THEN** an IllegalArgumentException "No action named \"nothing\" is declared"

### Requirement: An action priced from its fields
`Actions.price(action, units, fields)` and `GET {base}/actions/{action}/price` SHALL answer what an action costs for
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

## REMOVED Requirements

### Requirement: Action classes in place of Action.of
**Reason**: There is no `Action.of` any more to be in place of: classes are the one way to declare work.
**Migration**: The same requirement, renamed "Action classes: units, calls lists and cost", with `@Spends`.
