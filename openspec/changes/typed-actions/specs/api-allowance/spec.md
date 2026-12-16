## ADDED Requirements

### Requirement: Actions as classes
A class implementing `StewardAction` SHALL be an action named after its class in kebab case; with `@StewardApi` and
`@Cost` it SHALL be priced, confirmed and run like an `Action` of that API and cost; one without SHALL cost nothing
and SHALL be refused by `run`.

Checked by: `TypedActionsTest`

#### Scenario: Costed
- **WHEN** `@StewardApi("scores-api") @Cost("2") record LiveRefresh(long game, String league)` is run with 900 of 1,000 remaining and its work spends 2 calls
- **THEN** 898 remain, its plan's estimate is 2, and its name is "live-refresh"

#### Scenario: Free
- **WHEN** `record GameFinished(String league, long game, List<Long> team)` is published
- **THEN** nothing is spent, and running it is refused with "GameFinished costs nothing"

### Requirement: Stale on an action
An endpoint with `@StaleOn(A.class)` SHALL become due for the calls whose parameters match an action of class `A`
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
An endpoint with `@StaleOn(value = A.class, now = true)` SHALL have its matching calls fetched when `A` happens, each
checked like any call; what's refused SHALL stay due, with a warning.

Checked by: `StaleOnTest`

#### Scenario: Now
- **WHEN** `stats(game)` has `@StaleOn(value = LiveRefresh.class, now = true)` and `LiveRefresh(42, "PL")` is run with 900 remaining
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
An action class named by `@StaleOn` whose fields fill none of the endpoint's parameters SHALL fail the start, naming
the endpoint and the class.

Checked by: `StaleOnTest`

#### Scenario: Wrong fields
- **WHEN** `fixtures(league)` has `@StaleOn(OrderShipped.class)` and `OrderShipped` has only `orderId`
- **THEN** start fails with "Wrong.fixtures: OrderShipped has no field named like its parameters (league)"

### Requirement: Spring events
In Spring Boot, publishing a `StewardAction` as a Spring event SHALL do what `steward.publish` does.

Checked by: `StaleOnTest`

#### Scenario: Published
- **WHEN** the app calls `publisher.publishEvent(new GameFinished("PL", 5512, List.of(64L)))`
- **THEN** `results("PL")` is due

### Requirement: Calls lists in the app's words
With `@Describe(what, why, group)`, a call SHALL read as its values' names and `what`, with `why`, grouped by the name
of the `group` parameter's value; names come from a `CallNames`, else the values. A call not due SHALL say why.

Checked by: `DescribeTest`

#### Scenario: Results
- **WHEN** `results(league)` has `@Describe(what = "results", why = "scores for form and the model", group = "league")`, `CallNames` gives "Premier League" for PL, and `@StaleOn(GameFinished.class)` with nothing published since its fetch
- **THEN** its call reads "Premier League · results", why "scores for form and the model", group "Premier League", not due: "waiting for GameFinished"

#### Scenario: By age
- **WHEN** `table(league)` has `@StaleAfter("6h")` and was fetched 2 hours ago
- **THEN** it isn't due: "fetched 2 h ago"

### Requirement: Actions in the web API by class
The web API SHALL answer `/actions/{name}/confirmation` for an action class by its kebab-case name, building it from
query parameters by field name; a missing field SHALL be a 400 naming it.

Checked by: `StewardWebControllerTest`

#### Scenario: Live refresh
- **WHEN** `GET /steward/actions/live-refresh/confirmation?game=42&league=PL` with 900 remaining, 50 kept spare
- **THEN** 200 with the choice "3 calls · fits · 847 to spare" (2 + the stats it sets off)

#### Scenario: Missing field
- **WHEN** `GET /steward/actions/live-refresh/confirmation?game=42`
- **THEN** a 400 whose `detail` is "live-refresh needs league"
