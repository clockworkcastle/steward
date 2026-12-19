## ADDED Requirements

### Requirement: Hooks for adapters
What a client adapter or a test tells Steward SHALL be on `steward.hooks()`: `check`, `spent`, `said`, `answered`,
`refusedByApi`, `rateLimited`, `pace`, `usage`, `catchUp` and `refusals`. `Steward` itself SHALL have none of them.

Checked by: `HooksTest`, `PublicApiTest`

#### Scenario: The API said
- **WHEN** `steward.hooks().said("scores-api", 52L, 1000L, null)` runs on a 1,000-a-day allowance
- **THEN** `steward.balance("scores-api").remaining()` is 52, and `Steward.said` isn't in the public API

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
`Estimate`, `Calls.Answer` and `Calls.Line` SHALL have no public constructor; Steward's web API and Actuator endpoint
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

## MODIFIED Requirements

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

### Requirement: Actions checked at start
An action class named by `@Stale(on)` whose fields fill none of the endpoint's parameters SHALL fail the start, naming
the endpoint and the class.

Checked by: `StaleOnTest`

#### Scenario: Wrong fields
- **WHEN** `fixtures(league)` has `@Stale(on = OrderShipped.class)` and `OrderShipped` has only `orderId`
- **THEN** start fails with "Wrong.fixtures: OrderShipped has no field named like its parameters (league)"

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

### Requirement: The app's own last fetch carried over
`endpoints.call(method, values...).fetchedBefore(at)` SHALL note a call as fetched at that time only if Steward has no
fetch for it yet, so an app moving onto endpoints doesn't fetch everything again; it SHALL make no call.

Checked by: `StaleOnTest`

#### Scenario: An hour ago
- **WHEN** `table("PL")` (`@Stale(after = "6h")`) is noted as fetched an hour ago, then again as two days ago
- **THEN** reading it fetches nothing: the first time counts, and no call is made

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

### Requirement: Checked at start-up
Steward SHALL check every endpoint at start-up and stop the start, naming the method and what's wrong, for a SpEL
expression that doesn't parse, an `after` that isn't a method or makes a loop, or two overloads with the same number
of parameters; it SHALL warn about a `@SaveWith` method with no `@Stale(after)` or `stale-after` rule.

Checked by: `EndpointsTest`

#### Scenario: A typo
- **WHEN** `fixtures` has `values = "@settings.leages()"`
- **THEN** the start stops: "ScoresApi.fixtures: @ForEach values: no method leages() on bean settings"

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
