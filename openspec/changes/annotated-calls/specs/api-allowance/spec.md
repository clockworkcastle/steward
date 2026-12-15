## ADDED Requirements

### Requirement: Endpoints from any annotated interface
An interface marked as calling an allowance (`@StewardApi`), implemented by the app's own class, SHALL be wrapped as an
HTTP interface's client is: each method an endpoint, with any number of parameters, its annotations read the same way
(`@Cost`, `@Importance`, `@StaleAfter`, `@SaveWith`, `@Pages`, `@ForEach`, `@With`, `@StepByStep`), its calls checked,
counted, saved and noted, read and planned.

Checked by: `AnnotatedCallsTest`

#### Scenario: Called through the app's class
- **WHEN** `ScoresCalls.odds("ev-1", [h2h, totals], [uk])` has `@Cost("#markets.size() * #regions.size()")` and 902 are left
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

### Requirement: Every way the docs show
Each of the three ways to define endpoints (an HTTP interface, a Java HttpClient, a vendor's SDK) SHALL work as the
docs show it, both in Spring Boot and without it; without Spring Boot, the Java HttpClient and SDK ways SHALL need
only Steward, spring-expression and spring-tx, not Spring Boot or Spring's web library.

Checked by: `EndpointsAutoConfigurationTest`, `EndpointsTest`, `HttpClientCallsTest`, `AnnotatedCallsTest`, `NoWebTest`

#### Scenario: Java HttpClient, without Spring Boot
- **WHEN** `endpoints.register(ScoresCalls.class, new HttpScoresCalls(new AllowanceHttpClient(…), url))` is called for PL and the API says 587 remaining
- **THEN** one request is sent, 587 are remaining (not 586: counted once), PL is saved, and ELC and FAC are still due

#### Scenario: Java HttpClient, in Spring Boot
- **WHEN** the same class is a `@Bean` and the API says nothing of its count
- **THEN** the bean the app is given is Steward's, one request is sent, and 1 is spent

#### Scenario: Without Spring's web library
- **WHEN** an app with only Steward, spring-expression and spring-tx registers its SDK class for an interface marked `@StewardApi("scores-api")` and calls it for PL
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
- **WHEN** `fixtures` has `@StaleAfter("1h")`, a rule says `call: ScoresCalls.fixtures` is stale after 6h, and PL was fetched at 10:00
- **THEN** at 12:00 a read of PL doesn't call

### Requirement: A one-off call
A call that isn't defined SHALL be checked before it runs and counted after, at its cost and importance; one whose cost
is known only from its response SHALL be checked at its most and counted at what the response says. One that throws
SHALL spend nothing.

Checked by: `HandCallsTest`

#### Scenario: Plain
- **WHEN** `steward.call("scores-api").run(() -> sdk.fixtures("PL"))` runs with 902 left
- **THEN** 901 are left

#### Scenario: Nothing for an empty one
- **WHEN** a call is at most 100, counted as 0 when its list is empty, and the SDK returns an empty list
- **THEN** it's checked against 100 before it runs, and nothing is counted

### Requirement: The spend forms until 1.0
`steward.spend(resource, cost, call)`, `spend(resource, cost, priority, call)` and `spend(resource, most, call, cost)`
SHALL keep working, deprecated, until 1.0.

Checked by: `HandCallsTest`

#### Scenario: An old form
- **WHEN** `steward.spend("scores-api", 1, () -> sdk.fixtures("PL"))` runs with 902 left
- **THEN** 901 are left, as with `steward.call`
