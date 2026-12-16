## ADDED Requirements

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
A save registered with `Endpoints.save(...)` while the app's class makes a call SHALL run, with the fetch log's row, in
one transaction after the call returns; a save that fails SHALL log nothing and leave the call due. Outside a Steward
call it SHALL just run.

Checked by: `TypedRulesTest`

#### Scenario: Saved and logged
- **WHEN** `GoalCalls.fixtures("PL")` calls `Endpoints.save(() -> stats.saveFixtures("PL", body))` and returns
- **THEN** the fixtures are saved, `fixtures(PL)` is logged as fetched, and it isn't due for 6 hours

#### Scenario: Save fails
- **WHEN** the registered save throws
- **THEN** nothing is logged, `fixtures(PL)` stays due, and the call is still counted

### Requirement: Action classes in place of Action.of
An action class SHALL run and be confirmed `units` times (cost × units), SHALL take a calls list
(`Calls.of(Squads.class, …)`), "up to" from `@UpTo` and priority from `@Importance`; one implementing `cost()` SHALL
cost what it returns.

Checked by: `TypedActionsTest`

#### Scenario: Units
- **WHEN** `@StewardApi("goal-api") @Cost(1) @UpTo record Squads()` is confirmed with `units` 40 and 900 remaining
- **THEN** the choice reads "up to 40 calls · 850 remaining" (50 kept spare)

#### Scenario: Computed cost
- **WHEN** `record LiveRefresh(int games, boolean commentary)` returns `games * (commentary ? 3 : 2)` and is run for 2 games with commentary
- **THEN** its estimate is 6 calls

## MODIFIED Requirements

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
`@Pages(param, atMost, until)` SHALL call pages from 1 while the `until` class says it isn't the last and the limit
isn't reached, saving and counting each, and an estimate SHALL count `atMost` until the call's page count is learnt.

Checked by: `EndpointsTest`

#### Scenario: Three of five pages
- **WHEN** `results` has `@Pages(param = "page", atMost = 5, until = LastPage.class)`, which is true when the page equals the total, and PL has 3 pages
- **THEN** pages 1, 2 and 3 are called, saved and counted, and page 4 isn't

#### Scenario: Learnt
- **WHEN** 3 fetches of `results(PL)` took 3, 3 and 4 pages
- **THEN** its estimate reads "4 calls" (the average, rounded up), not "up to 5 calls"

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

### Requirement: Actions as classes
A class implementing `StewardAction` SHALL be an action named after its class in kebab case; with `@StewardApi` and a
cost (`@Cost`, or `cost()`) it SHALL be priced, confirmed and run like an `Action` of that API and cost; one without
SHALL cost nothing and SHALL be refused by `run`.

Checked by: `TypedActionsTest`

#### Scenario: Costed
- **WHEN** `@StewardApi("scores-api") @Cost(2) record LiveRefresh(long game, String league)` is run with 900 of 1,000 remaining and its work spends 2 calls
- **THEN** 898 remain, its plan's estimate is 2, and its name is "live-refresh"

#### Scenario: Free
- **WHEN** `record GameFinished(String league, long game, List<Long> team)` is published
- **THEN** nothing is spent, and running it is refused with "GameFinished costs nothing"

### Requirement: Endpoints from any annotated interface
An interface marked as calling an allowance (`@StewardApi`), implemented by the app's own class, SHALL be wrapped as an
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
- **WHEN** `endpoints.register(ScoresCalls.class, sdk)` is given an interface marked `@StewardApi("scores-api")`
- **THEN** its calls are counted for scores-api, the allowance read from the mark

#### Scenario: Not marked
- **WHEN** `endpoints.register(Unmarked.class, client)` is given an interface without `@StewardApi`
- **THEN** it throws "Unmarked isn't marked @StewardApi: mark it, or name its allowance: register(api, client, "scores-api")"

#### Scenario: In Spring Boot
- **WHEN** a bean implements an interface marked `@StewardApi("scores-api")`
- **THEN** the bean the app is given is Steward's, and its calls are counted for scores-api
