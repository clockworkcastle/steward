## ADDED Requirements

### Requirement: Stale on events
An endpoint with `@StaleOn(E.class)` SHALL become due for the calls whose parameters match an event of class `E`
that happened after they were fetched, matched by name; an event with no fields SHALL make all its calls due.

Checked by: `StaleOnTest`

#### Scenario: One league
- **WHEN** `results(league)` was fetched for PL and ELC at 10:00 and `GameFinished("PL", 57)` happens at 12:00
- **THEN** `results("PL")` is due with "GameFinished since it was fetched" and `results("ELC")` is not

#### Scenario: By team
- **WHEN** `squad(team)` was fetched for 57 and 61 and `GameFinished("PL", 57)` happens
- **THEN** only `squad(57)` is due

#### Scenario: No fields
- **WHEN** `teams(league)` has `@StaleOn(NewSeason.class)` and `NewSeason()` happens
- **THEN** every `teams` call is due

#### Scenario: Kept over a restart
- **WHEN** `GameFinished("PL", 57)` happens, the app restarts with the database store, and `results("PL")` is read
- **THEN** it is due

### Requirement: Events checked at start
An event class named by `@StaleOn` whose fields fill none of the endpoint's parameters SHALL fail the start, naming
the endpoint and the class.

Checked by: `StaleOnTest`

#### Scenario: Wrong fields
- **WHEN** `fixtures(league)` has `@StaleOn(OrderShipped.class)` and `OrderShipped` has only `orderId`
- **THEN** start fails with "GoalApi.fixtures: OrderShipped has no field named like its parameters (league)"

### Requirement: Spring events
In Spring Boot, publishing an event whose class an `@StaleOn` names SHALL do what `endpoints.happened(event)` does.

Checked by: `StaleOnTest`

#### Scenario: Published
- **WHEN** the app calls `publisher.publishEvent(new GameFinished("PL", 57))`
- **THEN** `results("PL")` is due

### Requirement: Calls lists in the app's words
With `@Describe(what, why, group)`, a call in a calls list SHALL read as its values' names and `what`, with `why`, and
its group the name of the `group` parameter's value; names come from a `CallNames`, else the values. A call not due
SHALL say why in words.

Checked by: `DescribeTest`

#### Scenario: Results
- **WHEN** `results(league)` has `@Describe(what = "results", why = "scores for form and the model", group = "league")`, `CallNames` gives "Premier League" for PL, and it was fetched 2 hours ago with `@StaleOn(GameFinished.class)`
- **THEN** its call reads "Premier League · results", why "scores for form and the model", group "Premier League", not due: "waiting for GameFinished"
