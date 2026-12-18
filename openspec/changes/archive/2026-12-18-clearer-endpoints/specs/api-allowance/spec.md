## ADDED Requirements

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
The handle's `read`, `readWithInfo`, `evict` and `fetchedBefore` SHALL do what the endpoint-wide `read`,
`readWithInfo`, `evict` and `fetched` do; those SHALL still work in 0.14, deprecated.

Checked by: `CallHandleTest`, `DeprecatedNamesTest`

#### Scenario: Same answer either way
- **WHEN** PL isn't due and `call(ScoresApi::fixtures, "PL").read(reader)` and the deprecated `read(ScoresApi::fixtures, "PL", reader)` both run
- **THEN** both return the reader's result and neither makes a call

### Requirement: Rules given the call
A rule class (`LastPage`, `ExpectedPages`, `Saver`) SHALL be able to take the call (`StewardEndpoints.Call`)
in place of an arguments record, its values read by parameter name; a record SHALL still work. Steward SHALL provide
`LastPage.WhenEmpty` (the page has no items) and `LastPage.WhenShort` (fewer items than a full page, the size from
`@Pages(size)`), finding the items as the response itself when it's a list, else its first list field.

Checked by: `PageRulesTest`

#### Scenario: By name
- **WHEN** `results(league, page)`'s `until` rule is `boolean last(Results r, Call call)` reading `call.arg("league")`, and PL is called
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

## MODIFIED Requirements

### Requirement: The app's own last fetch carried over
`endpoints.call(method, values...).fetchedBefore(at)` SHALL note a call as fetched at that time only if Steward has no
fetch for it yet, so an app moving onto endpoints doesn't fetch everything again; it SHALL make no call. The 0.13 name
`endpoints.fetched(method, values, at)` SHALL do the same, deprecated.

Checked by: `StaleOnTest`

#### Scenario: An hour ago
- **WHEN** `table("PL")` (`@Stale(after = "6h")`) is noted as fetched an hour ago, then again as two days ago
- **THEN** reading it fetches nothing: the first time counts, and no call is made

### Requirement: A one-off call
A call that isn't defined SHALL be checked before it runs and counted after, at its cost and priority (`.priority(p)`, else the caller's); one whose cost
is known only from its response SHALL be checked at its most and counted at what the response says. One that throws
SHALL spend nothing. It SHALL be made with `steward.spend(resource)`; `steward.call(resource)` SHALL do the same in
0.14, deprecated.

Checked by: `HandCallsTest`, `DeprecatedNamesTest`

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
`after` that isn't a duration or `forever` SHALL stop the start. `@StaleAfter` SHALL mean `@Stale(after)` in 0.14,
deprecated, and a method with both SHALL stop the start.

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

### Requirement: Stale on an action
An endpoint with `@Stale(on = A.class)` SHALL become due for the calls whose parameters match an action of class `A`
that happened (published, or run to the end) after they were fetched, matched by name; a field holding several values
SHALL match each; an action with no fields SHALL match every call. It SHALL stay due across a restart. `@StaleOn(A.class)`
SHALL mean the same in 0.14, deprecated.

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
