## ADDED Requirements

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
`@ForEach(param, values)` SHALL make one call per value, and `@With(param, value)` SHALL fill a parameter the same for
every call. Values SHALL be read each time they're needed.

Checked by: `EndpointsTest`

#### Scenario: One per league
- **WHEN** `fixtures` has `@ForEach(param = "league", values = "@settings.leagues()")` and the settings tick PL, ELC and FAC
- **THEN** its calls are `fixtures(PL)`, `fixtures(ELC)` and `fixtures(FAC)`

#### Scenario: A setting changes
- **WHEN** the settings then tick only PL
- **THEN** its calls are `fixtures(PL)` alone

#### Scenario: The same for every call
- **WHEN** `extraMarkets` has `@With(param = "markets", value = "@settings.extraMarkets()")` and 3 markets are ticked
- **THEN** each of its calls carries those 3 markets

### Requirement: Values not known yet
When `@ForEach` gives no values and has `atMost`, an estimate SHALL count `atMost`, worded "up to", at its most; with
`after`, a plan SHALL make that call first and then list the real values.

Checked by: `EndpointsTest`, `EndpointPlansTest`

#### Scenario: Squads before fixtures
- **WHEN** no fixtures are saved, `squad` has `atMost = "@settings.clubCount()"` (92) and `after = "fixtures"`
- **THEN** its estimate reads "up to 92 calls", and its breakdown says "list known after fixtures"

#### Scenario: Known after the run
- **WHEN** that plan runs and the saved fixtures name 44 teams
- **THEN** fixtures are fetched first and 44 squad calls are made, not 92

### Requirement: Pages
`@Pages(param, atMost, until)` SHALL call pages from 1 while `until` is false and the limit isn't reached, saving and
counting each, and an estimate SHALL count `atMost` until the call's page count is learnt.

Checked by: `EndpointsTest`

#### Scenario: Three of five pages
- **WHEN** `results` has `@Pages(param = "page", atMost = 5, until = "#response.page() >= #response.totalPages()")` and PL has 3 pages
- **THEN** pages 1, 2 and 3 are called, saved and counted, and page 4 isn't

#### Scenario: Learnt
- **WHEN** 3 fetches of `results(PL)` took 3, 3 and 4 pages
- **THEN** its estimate reads "4 calls" (the average, rounded up), not "up to 5 calls"

### Requirement: A call's cost
A call SHALL cost its `@Cost` (a number, or an expression over its arguments), else what its endpoint has been learnt
to cost from the API's headers, else 1; and Steward SHALL warn when `@Cost` and the headers disagree by more than a third.

Checked by: `EndpointsTest`

#### Scenario: From its arguments
- **WHEN** `extraMarkets` has `@Cost("#markets.size() * #regions.size()")` and is called with 4 markets and 1 region
- **THEN** its estimate is "4 credits"

#### Scenario: Learnt
- **WHEN** `squad` has no `@Cost` and the API's remaining count fell by 2 on each of its last 3 calls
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
rule for its path (configuration overrides code), the method's `@StaleAfter`; with none, it SHALL always be due. A
`@StaleAfter` that isn't a duration or `forever` SHALL stop the start.

Checked by: `EndpointsTest`

#### Scenario: On the method
- **WHEN** `squad` has `@StaleAfter("1d")`, no rule matches `/teams/*/squad`, and squad 1 was fetched at 10:00
- **THEN** at 09:00 the next day it isn't due, and at 11:00 it is

#### Scenario: A rule overrides the method
- **WHEN** `fixtures` has `@StaleAfter("1h")` and the allowance has `/fixtures/**` stale after 6h, and PL was fetched at 10:00
- **THEN** at 12:00 PL isn't due

#### Scenario: Not a duration
- **WHEN** a method has `@StaleAfter("often")`
- **THEN** the start stops: "BadStaleness.fixtures: @StaleAfter is a duration (6h, 30m, 1d) or forever, not often"

### Requirement: How important a call is
An endpoint's calls SHALL run at its `@Importance` priority; without one, at its caller's (`Steward.at`), else NORMAL.

Checked by: `EndpointsTest`

#### Scenario: The caller's priority
- **WHEN** 200 of 950 are left (under the 30% floor) and `odds`, which has no `@Importance`, is called inside
  `Steward.at(Priority.OPTIONAL, ...)`
- **THEN** the call is refused before it's sent

### Requirement: Saved with the fetch
After a successful call of a `@SaveWith` method, Steward SHALL pass the response to the saver and log the fetch in one
transaction after the HTTP call; a save that fails SHALL log nothing and leave the call due.

Checked by: `FetchLogTest`

#### Scenario: Saved
- **WHEN** `fixtures("PL")` has `@SaveWith("@fixtureRepository.saveAll(#response)")` and returns 10 fixtures
- **THEN** the repository saves all 10 and the fetch is logged

#### Scenario: Save fails
- **WHEN** the saver throws
- **THEN** nothing is logged, PL stays due, and the call is still counted (it was made)

#### Scenario: Called directly
- **WHEN** the app's own code calls `scoresApi.fixtures("PL")`
- **THEN** it's saved and logged as in a plan

### Requirement: Reads
`endpoints.read(method, args, reader)` SHALL fetch first only when the call is due and affordable, then run the reader;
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
Inside `Endpoints.refetch` a read SHALL fetch whatever its age; inside `Endpoints.savedOnly` it SHALL never fetch;
`endpoints.evict(method, args)` SHALL make a call due; a read's own staleness and a `StalenessPolicy` SHALL replace the rule.

Checked by: `ReadsTest`

#### Scenario: A Refresh button
- **WHEN** PL was fetched 10 minutes ago and a read runs inside `Endpoints.refetch`
- **THEN** PL is fetched, saved and logged

#### Scenario: Offline
- **WHEN** ELC is due and a read runs inside `Endpoints.savedOnly`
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
of parameters; it SHALL warn about a `@SaveWith` method with no `@StaleAfter` or `stale-after` rule.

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
