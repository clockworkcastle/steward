## ADDED Requirements

### Requirement: Actions as classes
A class implementing `StewardAction` SHALL be an action named after its class in kebab case; with `@StewardApi` and
`@Cost` it SHALL be priced, confirmed and run like an `Action` of that API and cost.

Checked by: `TypedActionsTest`

#### Scenario: Costed
- **WHEN** `@StewardApi("goal-api") @Cost(2) record LiveRefresh(long game, String league)` is run with 900 of 1,000 remaining
- **THEN** 2 calls are counted, 898 remain, and its name is "live-refresh"

#### Scenario: Free
- **WHEN** `record GameFinished(String league, long game, List<Long> team)` is published
- **THEN** nothing is counted

### Requirement: Stale on an action
An endpoint with `@StaleOn(A.class)` SHALL become due for the calls whose parameters match an action of class `A`
that happened (published, or run to the end) after they were fetched, matched by name; a field holding several values
SHALL match each; an action with no fields SHALL match every call. It SHALL stay due across a restart.

Checked by: `StaleOnTest`

#### Scenario: One league
- **WHEN** `results(league)` was fetched for PL and ELC at 10:00 and `GameFinished("PL", 5512, [64, 65])` is published at 12:00
- **THEN** `results("PL")` is due with "GameFinished since it was fetched" and `results("ELC")` is not

#### Scenario: Both teams
- **WHEN** `squad(team)` was fetched for 64, 65 and 66 and that `GameFinished` is published
- **THEN** `squad(64)` and `squad(65)` are due and `squad(66)` is not

#### Scenario: Over a restart
- **WHEN** it is published, the app restarts with the database store, and `results("PL")` is read
- **THEN** it is due

### Requirement: Fetched straight away
An endpoint with `@StaleOn(value = A.class, now = true)` SHALL have its matching calls fetched when `A` happens, at its
priority and within the allowance; what doesn't fit SHALL stay due, with a warning.

Checked by: `StaleOnTest`

#### Scenario: Now
- **WHEN** `results` has `now = true` and `GameFinished("PL", 5512, [64, 65])` is published with 900 remaining
- **THEN** `results("PL")` is fetched once and 899 remain

#### Scenario: Doesn't fit
- **WHEN** the same with 50 remaining, all kept spare
- **THEN** nothing is fetched, `results("PL")` is due, and Steward warns that it was left for later

### Requirement: Estimates include what an action sets off
An estimate or confirmation of an action SHALL include the calls its `now = true` endpoints would make, following the
chain; a free action that sets off fetches SHALL have that cost.

Checked by: `ChainedCostsTest`

#### Scenario: Free but not free
- **WHEN** `results` (1 call) has `@StaleOn(value = GameFinished.class, now = true)` and `squad` has `@StaleOn(GameFinished.class)`
- **THEN** the estimate of `GameFinished("PL", 5512, [64, 65])` is 1 call

#### Scenario: Costed plus chain
- **WHEN** `stats(game)` (1 call) has `@StaleOn(value = LiveRefresh.class, now = true)`
- **THEN** the estimate of `LiveRefresh(42, "PL")` is 3 calls

### Requirement: Actions checked at start
An action class named by `@StaleOn` whose fields fill none of the endpoint's parameters, or a chain of `now = true`
that comes back to where it began, SHALL fail the start, naming them.

Checked by: `StaleOnTest`, `ChainedCostsTest`

#### Scenario: Wrong fields
- **WHEN** `fixtures(league)` has `@StaleOn(OrderShipped.class)` and `OrderShipped` has only `orderId`
- **THEN** start fails with "GoalApi.fixtures: OrderShipped has no field named like its parameters (league)"

### Requirement: Spring events
In Spring Boot, publishing a `StewardAction` as a Spring event SHALL do what `steward.publish` does.

Checked by: `StaleOnTest`

#### Scenario: Published
- **WHEN** the app calls `publisher.publishEvent(new GameFinished("PL", 5512, List.of(64L, 65L)))`
- **THEN** `results("PL")` is due

### Requirement: Calls lists in the app's words
With `@Describe(what, why, group)`, a call SHALL read as its values' names and `what`, with `why`, grouped by the name
of the `group` parameter's value; names come from a `CallNames`, else the values. A call not due SHALL say why.

Checked by: `DescribeTest`

#### Scenario: Results
- **WHEN** `results(league)` has `@Describe(what = "results", why = "scores for form and the model", group = "league")`, `CallNames` gives "Premier League" for PL, and `@StaleOn(GameFinished.class)` with nothing published since its fetch
- **THEN** its call reads "Premier League · results", why "scores for form and the model", group "Premier League", not due: "waiting for GameFinished"

### Requirement: Actions in the web API by class
The web API SHALL answer `/actions/{name}/confirmation` for an action class by its kebab-case name, building it from
query parameters by field name.

Checked by: `StewardWebControllerTest`

#### Scenario: Live refresh
- **WHEN** `GET /steward/actions/live-refresh/confirmation?game=42&league=PL` with 900 remaining
- **THEN** 200 with the choice "3 calls · 900 remaining" (2 + the stats it sets off)
