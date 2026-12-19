<h1><img src="docs/logo.svg" alt="Steward" height="96"></h1>

*In a castle, the steward keeps the provisions and decides how they're shared out.* Steward is part of [Clockwork Castle](https://github.com/clockworkcastle).

**Start:** [Install](#install) · [Configuration](#configuration)<br>
**Guide:** [Usage](#usage) ([Spend](#spend) · [Plan](#plan) · [Fetch](#fetch)) · [Troubleshooting](#troubleshooting) · [Monitoring](#monitoring) · [Testing](#testing)<br>
**More:** [Glossary](#glossary) · [Limitations](#limitations) · [Example Projects](#example-projects)

### Overview

#### What It Is

Steward is a lightweight Java library for managing the usage of strictly limited APIs. Describe an API's calls once,
and Steward knows every call your app can make: which are due, what they'll cost and whether they fit. It checks and
counts each one, and refetches your data only when it's due. Use it to:

- Stay within a free API tier, often restricted to a small number of requests a day or a month.
- Stop a billed API before you start paying, or before it gets too expensive.
- Keep a copy of an API's data fresh, in your own tables or cache, without spending calls you don't need to.

#### What It Isn't

Steward doesn't replace a gateway or a rate limiter. It won't:

- Protect your own API from too many requests. Use a gateway, such as
  [Spring Cloud Gateway](https://spring.io/projects/spring-cloud-gateway).
- Handle bursts or complex speed limits. Use a rate limiter, such as [Bucket4j](https://github.com/bucket4j/bucket4j).

### Features

- **[Endpoints](#endpoints)** – an API described once, as a Spring HTTP interface: every call known, estimates
  worked out, data refetched only when due.
- **[Plans](#plans)** – what work will cost before it runs, whether it fits and how many times.
- **[Asking First](#asking-first)** – whether to check with the person before costly work, and a smaller job if the
  whole won't fit.
- **[Priorities](#priorities)** – less important work stops first when a limit runs low.
- **[Balance](#balance)** – what's spent and remaining, in sync with the provider's own count.
- **[Calls](#calls)** – the calls behind a cost, which are due now, and in what order.
- **[Usage Level](#usage-level)** – None, Low, Medium or High: how many runs of a piece of work the allowance covers, and how many more fit now.
- **[Pooled Allowances](#pooled-allowances)** – one key for everyone: who used what, a ceiling per person, and
  started work keeping what it needs.
- **[Actual Cost](#actual-cost)** – what calls and runs really cost, learnt from the API's own count.
- **[Spare Capacity](#spare-capacity)** – background work uses what would otherwise go unused.

### Pick Your Path

Steward can do a little or a lot. Start with the row that matches your app, and add the next ones only when you want
them:

| Your app… | Start with | You get |
|---|---|---|
| already calls the API with Spring's `RestClient` | an [allowance](#allowances), and an `AllowanceInterceptor` on the client (as in [HTTP Interface](#http-interface)) | every call checked before it's sent and counted after; nothing else changes |
| calls it through the vendor's own Java library | an [allowance](#allowances), and `steward.spend(...)` or `@Spends` around the SDK's calls ([Vendor SDK](#vendor-sdk)) | the same, for an SDK Steward can't see into |
| should keep the last calls for what matters | [priorities](#priorities): `Steward.at(Priority.OPTIONAL, ...)` around background work | background work stops first when the limit runs low |
| needs to know what work costs before it runs | [actions](#actions) and [plans](#plans) | an [estimate](#estimate) to show or ask the person, and a smaller job when the whole won't fit |
| keeps a copy of the API's data | the API's calls [as an interface](#http-interface), with `@Stale(after)` and `@SaveWith` ([Fetch](#fetch)) | Steward knows every call: it refetches only what's due and prices work with no counts from you |

Each row works on its own; the last is the most Steward can do. The words used throughout are in the
[glossary](#glossary).

### Modes

An allowance is one of two modes, set with its `mode` option; everything else works the same in both:

- **Individual** (the default) – one account, with nobody's share counted: a person's own key, or a service's key
  that nobody else uses.
- **[Pooled](#pooled-allowances)** – one key shared by many people, each person's share counted and capped.

An app can mix them, one per allowance: a paid API's key shared by everyone (pooled), beside a free API's key that
only the app itself spends (individual).

### How It Works

On every call:

1. **Check** – is there enough remaining at the call's priority? It asks the [usage check](#usage-check) first if the resource's count is
   old, and refuses the call, saying why, if not.
2. **Wait** – for a free slot, if the resource also has a speed limit.
3. **Send** – the request, untouched.
4. **Count** – from the response: the resource's own count, or your estimated cost. A refused call isn't counted, and
   anything that doesn't add up becomes a warning.

When a limit runs low, less important work stops first: optional work at 30% remaining (configurable), then normal work at
the reserve. Essential work may spend everything.

One call, from your code to the API and back:

```mermaid
sequenceDiagram
    participant App as Your code
    participant S as Steward
    participant API as The API
    App->>S: a call (essential)
    S->>S: enough remaining at this priority?
    alt yes
        S->>API: the request
        API-->>S: the response + X-RateLimit-Remaining: 587
        S->>S: keep 587 (the API's own count)
        S-->>App: the response
    else no
        S-->>App: Steward.Refused: "1 call needed, 0 remaining until it resets"
    end
```

How Steward keeps its count right, and when it can drift, is in [How Calls Are Counted](#how-calls-are-counted).

**Names.** What your app implements or injects carries Steward's name, so it can't clash with another library's
`Action` or `Endpoints` (Java has no import aliases): `Steward`, `StewardAllowance`, `StewardAction`,
`StewardEndpoints`, `StewardActions`, as Spring's own `JdbcTemplate` and `RestClient` do. What Steward hands back
(`Plan`, `Job`, `Calls`, `Estimate`, `Level`, `Balance`, `ActionInfo`) and the annotations (`@Spends`, `@Cost`…)
are named for what they are; so are `Calls` and `ExpectedPages`, which an app may implement but no other library has.

### Example

Every example in these docs is one app calling a made-up football scores API, with a limit of 1,000 calls a day.

| Endpoint | Gives | Costs |
|---|---|---|
| `GET /fixtures/{league}` | this week's fixtures | 1 call |
| `GET /results/{league}?page=` | last season's results, a page at a time | 1 call a page |
| `GET /teams/{id}/squad` | a team's players | 1 call |
| `GET /odds/{event}?markets=&regions=` | a fixture's odds | 1 call per market per region |
| `GET /matches/{id}/live` | a live match's score and minute | 1 call |
| `GET /matches/{id}/stats` | a live match's stats | 1 call |
| `GET /matches/{id}/events/{n}` | a goal, card or substitution's details | 1 call each |
| `GET /usage` | calls remaining today (read by the [allowance](#not-in-a-header), not the interface) | free |

---

## Install

Steward is one jar, and needs only Java 25.

### From Maven Central

Not yet: Steward isn't on Maven Central. Once it is, this will be all you need:

```xml
<dependency>
  <groupId>io.github.clockworkcastle</groupId>
  <artifactId>steward</artifactId>
  <version>0.13.0</version>
</dependency>
```

### From Source

1. **Clone** – this repo, and check out the `v0.13.0` tag.
2. **Build** – into your local Maven repository:

   ```
   mvn install
   ```

3. **Add** – it to your app, as above.

## Configuration

After [installing](#install), tell Steward about each API your app calls, such as the Football Scores API in the
[example](#example) (not an API your app serves), and where to keep its count:

1. **[Endpoints](#endpoints)** – define the endpoints you use once, as an interface, register it and call it.
2. **[Allowances](#allowances)** – how much of each API you may use, its [usage headers](#usage-headers), and how long
   its calls go stale.
3. **[Storage](#storage)** – where Steward keeps its count: your database, memory, or somewhere else.

### Endpoints

Define each endpoint of the API you're using. Every call your app makes to it goes through Steward, which [stops](#when-a-call-is-refused) any call
that would go over your [allowance](#allowances) and saves the last of it for [important](#priorities) calls. You can
then [estimate](#estimate) how many calls a task will use, see its [breakdown](#breakdown), [ask first](#asking-first)
with the user before spending, and [run](#plans) only the calls whose data is stale and needs fetching again.

Define them in one of three ways:

- **Spring HTTP interface** (recommended) – needs the least code.
- **Java HttpClient** – for apps without Spring.
- **Vendor SDK** – the API's own Java library.

Steward has nothing to do with authentication: add the API's key or token as you would without Steward, in an
interceptor, your class or the SDK. Don't make it an argument of the interface's methods; Steward never stores one,
and skips a parameter named `key`, `apiKey`, `api_key`, `token` or `access_token` if you do.

<!-- tabs: on the docs site, these are tabs -->

#### HTTP Interface

##### Define Endpoints

Define an `@HttpExchange` interface, with one method for each endpoint you use. Spring's annotations describe the request, and Steward's describe the endpoint:
what a call costs, how important it is, and when its data goes stale.

<!-- code-tabs -->

```java
@HttpExchange
public interface ScoresApi {

    @GetExchange("/fixtures/{league}")
    @Stale(after = "6h")                                   // due again once it's 6 hours old
    List<Fixture> fixtures(@PathVariable String league);

    @GetExchange("/results/{league}")
    @Pages(param = "page", atMost = 5, until = LastResultsPage.class)
    @RunsAt(OPTIONAL)                      // only while plenty is left
    @Stale(after = "forever")                              // last season never changes
    Results results(@PathVariable String league, @RequestParam int page);

    @GetExchange("/teams/{id}/squad")
    @Stale(after = "1d")
    Squad squad(@PathVariable long id);

    @GetExchange("/odds/{event}")
    @Stale(after = "10m")
    @Cost(1)                                            // 1 per market per region
    EventOdds odds(@PathVariable String event, @RequestParam @CostEach List<String> markets,
                   @RequestParam @CostEach List<String> regions);

    @GetExchange("/matches/{id}/live")                  // live: no @Stale(after), so every call goes out
    Live live(@PathVariable long id);

    @GetExchange("/matches/{id}/stats")
    Stats stats(@PathVariable long id);

    @GetExchange("/matches/{id}/events/{n}")
    MatchEvent event(@PathVariable long id, @PathVariable int n);
}
```

<sub>Example: [Football Scores API](#example)</sub>

##### Annotations

| Annotation | From | What it says | Default |
|---|---|---|---|
| `@Cost(1)` | Steward | what one call costs, before it's sent; on the interface, every method without its own ([any rule](#each-calls-values)) | learnt from the API's headers; 1 until then |
| `@CostEach` | Steward | on a parameter: the cost multiplies by its items (a list's size, a comma-separated text's parts, a number) | – |
| `@DeleteExchange`, `@PatchExchange`, `@PostExchange`, `@PutExchange` | Spring | the same as `@GetExchange`, for DELETE, PATCH, POST and PUT | – |
| `@GetExchange("/fixtures/{league}")` | Spring | send a GET request to this path | – |
| `@HttpExchange` | Spring | on the interface: it's an HTTP client; with a path, the start every method's path shares | – |
| `@RunsAt(OPTIONAL)` | Steward | the [priority](#priorities) its calls run at (`OPTIONAL` by static import from `Priority`) | `NORMAL` |
| `@Pages(param = "page", atMost = 5, until = LastResultsPage.class)` | Steward | it comes a page at a time, until your class says the response was the last; `expect = SeasonSaved.class`: how many pages your class expects a call to take (empty: not known), counted before what Steward has learnt or `atMost` | one page |
| `@PathVariable` | Spring | this parameter fills `{league}` in the path | – |
| `@RequestBody` | Spring | this parameter is sent as the request's body | – |
| `@RequestHeader("X-Season")` | Spring | this parameter is sent as a header | – |
| `@RequestParam` | Spring | this parameter is sent in the query: `?page=2` | – |
| `@Stale(after = "6h")` | Steward | how long after it's fetched its data goes stale and it's due again: a duration or `forever` | always due |
| `@Stale(on = GameFinished.class)` | Steward | the [actions](#actions) it goes stale on; `now = true`: fetched straight away | never by an action |
| `@Describe(what, why, group)` | Steward | how its calls read in [lists of calls](#breakdown) | its name and values |

<!-- /code-tabs -->

##### Register It

<!-- tabs: on the docs site, these are tabs -->

###### In Spring Boot

Put the interface in an HTTP service group with the same name as its [allowance](#allowances):

```java
@Configuration(proxyBeanMethods = false)
@ImportHttpServices(group = "scores-api", types = ScoresApi.class)
class ApiConfig { }
```

<sub>Example: [Football Scores API](#example)</sub>

Give the group the API's address in `application.yaml`:

```yaml
spring:
  http:
    serviceclient:
      scores-api:
        base-url: https://api.football-scores.example
```

<sub>Example: [Football Scores API](#example)</sub>

Then use the `ScoresApi` bean wherever you need it.

###### Without Spring Boot

Build the client with Spring's `HttpServiceProxyFactory`, and give it to `register`:

```java
RestClient client = RestClient.builder()
        .baseUrl("https://api.football-scores.example")
        .requestInterceptor(new AllowanceInterceptor(steward, "scores-api", 1))
        .build();
ScoresApi raw = HttpServiceProxyFactory.builderFor(RestClientAdapter.create(client)).build()
        .createClient(ScoresApi.class);

StewardEndpoints endpoints = new StewardEndpoints(steward);                                // steward: see Allowances
ScoresApi scoresApi = endpoints.register(ScoresApi.class, raw, "scores-api");   // use this one, not raw
```

<sub>Example: [Football Scores API](#example)</sub>

Your app needs Spring's `spring-web` library (for the HTTP interface), but not Spring Boot.

`AllowanceInterceptor` takes the `Steward`, the allowance's name, and what a call costs until the API's headers say. An
endpoint's own `@Cost` comes first.

<!-- /tabs -->

##### Call It

Call it like any other client. Every call is checked before it's sent and counted after:

```java
List<Fixture> fixtures = scoresApi.fixtures("PL");
Results results = scoresApi.results("PL", 1);
Squad squad = scoresApi.squad(57);
EventOdds odds = scoresApi.odds("ev-123", List.of("h2h"), List.of("uk"));
Live live = scoresApi.live(9001);
Stats stats = scoresApi.stats(9001);
MatchEvent event = scoresApi.event(9001, 3);
```

<sub>Example: [Football Scores API](#example)</sub>

#### Java HttpClient

##### Define Endpoints

First, define the interface. It's the same as the HTTP interface, but without Spring's request annotations. Mark it
with `@Spends`:

<!-- code-tabs -->

```java
@Spends("scores-api")
public interface ScoresApi {

    @Stale(after = "6h")
    List<Fixture> fixtures(String league);

    @Pages(param = "page", atMost = 5, until = LastResultsPage.class)
    @RunsAt(OPTIONAL)
    @Stale(after = "forever")
    Results results(String league, int page);

    @Stale(after = "1d")
    Squad squad(long id);

    @Cost(1)                                            // 1 per market per region
    @Stale(after = "10m")
    EventOdds odds(String event, @CostEach List<String> markets, @CostEach List<String> regions);

    Live live(long id);

    Stats stats(long id);

    MatchEvent event(long id, int n);
}
```

<sub>Example: [Football Scores API](#example)</sub>

##### Annotations

| Annotation | What it says | Default |
|---|---|---|
| `@Cost(1)` | what one call costs, before it's sent; on the interface, every method without its own ([any rule](#each-calls-values)) | learnt from the API's headers; 1 until then |
| `@CostEach` | on a parameter: the cost multiplies by its items (a list's size, a comma-separated text's parts, a number) | – |
| `@RunsAt(OPTIONAL)` | the [priority](#priorities) its calls run at (`OPTIONAL` by static import from `Priority`) | `NORMAL` |
| `@Pages(param = "page", atMost = 5, until = LastResultsPage.class)` | it comes a page at a time, until your class says the response was the last; `expect = SeasonSaved.class`: how many pages your class expects a call to take (empty: not known), counted before what Steward has learnt or `atMost` | one page |
| `@Stale(after = "6h")` | how long after it's fetched its data goes stale and it's due again: a duration or `forever` | always due |
| `@Stale(on = GameFinished.class)` | the [actions](#actions) it goes stale on; `now = true`: fetched straight away | never by an action |
| `@Describe(what, why, group)` | how its calls read in [lists of calls](#breakdown) | its name and values |
| `@Spends("scores-api")` | on the interface: the [allowance](#allowances) its calls spend | – (required) |

<!-- /code-tabs -->

##### Implement It

Implement it with your own class, sending each request through a Java HttpClient. Steward wraps the client, so
every request, `sendAsync` too, is counted from the API's own numbers:

```java
class HttpScoresApi implements ScoresApi {
    private static final String BASE = "https://api.football-scores.example";
    private final HttpClient http;
    private final JsonMapper json;

    HttpScoresApi(HttpClient http, JsonMapper json) {
        this.http = http;
        this.json = json;
    }

    public List<Fixture> fixtures(String league) { return getList("/fixtures/" + league, Fixture.class); }
    public Results results(String league, int page) { return get("/results/" + league + "?page=" + page, Results.class); }
    public Squad squad(long id) { return get("/teams/" + id + "/squad", Squad.class); }
    public EventOdds odds(String event, List<String> markets, List<String> regions) {
        return get("/odds/" + event + "?markets=" + String.join(",", markets)
                + "&regions=" + String.join(",", regions), EventOdds.class);
    }
    public Live live(long id) { return get("/matches/" + id + "/live", Live.class); }
    public Stats stats(long id) { return get("/matches/" + id + "/stats", Stats.class); }
    public MatchEvent event(long id, int n) { return get("/matches/" + id + "/events/" + n, MatchEvent.class); }
    private <T> T get(String path, Class<T> type) { return json.readValue(send(path), type); }

    private <T> List<T> getList(String path, Class<T> type) {
        return json.readValue(send(path), json.getTypeFactory().constructCollectionType(List.class, type));
    }

    private String send(String path) {
        HttpRequest request = HttpRequest.newBuilder(URI.create(BASE + path)).build();
        try {
            return http.send(request, BodyHandlers.ofString()).body();
        } catch (IOException | InterruptedException e) {
            throw new IllegalStateException(e);
        }
    }
}
```

<sub>Example: [Football Scores API](#example)</sub>

##### Register It

Two things are wrapped by Steward: the Java HttpClient your class sends requests through, so each request is counted
from the API's response, and your class, so Steward knows which endpoint each call is.

<!-- tabs: on the docs site, these are tabs -->

###### In Spring Boot

Make your class a bean, giving it a wrapped HttpClient. Steward wraps the bean too, so the `ScoresApi` your code is
given is Steward's:

<!-- code-tabs -->

```java
@Bean
ScoresApi scoresApi(Steward steward, JsonMapper json) {
    HttpClient http = new AllowanceHttpClient(HttpClient.newHttpClient(), steward, "scores-api", 1);   // counts each request
    return new HttpScoresApi(http, json);
}
```

<sub>Example: [Football Scores API](#example)</sub>

###### Arguments

In the order `new AllowanceHttpClient(...)` takes them:

| # | Argument | What it is | Required |
|---|---|---|---|
| 1 | `client` | the Java HttpClient to wrap | yes |
| 2 | `steward` | the `Steward` that keeps the count ([Allowances](#allowances)) | yes |
| 3 | `resource` | the allowance its requests spend (`"scores-api"`) | yes |
| 4 | `cost` | what a request costs until the API's response says; an endpoint's own `@Cost` comes first | yes |

<!-- /code-tabs -->

###### Without Spring Boot

Create `StewardEndpoints` once, wrap the HttpClient, then register your class and use what it returns:

<!-- code-tabs -->

```java
StewardEndpoints endpoints = new StewardEndpoints(steward);                                                    // once, for every API
HttpClient http = new AllowanceHttpClient(HttpClient.newHttpClient(), steward, "scores-api", 1);   // counts each request
ScoresApi scoresApi = endpoints.register(ScoresApi.class, new HttpScoresApi(http, json));      // use this, not your class
```

<sub>Example: [Football Scores API](#example)</sub>

###### Arguments

In the order `new AllowanceHttpClient(...)` takes them:

| # | Argument | What it is | Required |
|---|---|---|---|
| 1 | `client` | the Java HttpClient to wrap | yes |
| 2 | `steward` | the `Steward` that keeps the count ([Allowances](#allowances)) | yes |
| 3 | `resource` | the allowance its requests spend (`"scores-api"`) | yes |
| 4 | `cost` | what a request costs until the API's response says; an endpoint's own `@Cost` comes first | yes |

<!-- /code-tabs -->

Your app needs nothing from Spring.

<!-- /tabs -->

##### Call It

```java
List<Fixture> fixtures = scoresApi.fixtures("PL");
EventOdds odds = scoresApi.odds("ev-123", List.of("h2h"), List.of("uk"));
MatchEvent event = scoresApi.event(9001, 3);
```

<sub>Example: [Football Scores API](#example)</sub>

#### Vendor SDK

##### Define Endpoints

First, define the interface. It's the same as the HTTP interface, but without Spring's request annotations. Mark it
with `@Spends`:

<!-- code-tabs -->

```java
@Spends("scores-api")
public interface ScoresApi {

    @Stale(after = "6h")
    List<Fixture> fixtures(String league);

    @Pages(param = "page", atMost = 5, until = LastResultsPage.class)
    @RunsAt(OPTIONAL)
    @Stale(after = "forever")
    Results results(String league, int page);

    @Stale(after = "1d")
    Squad squad(long id);

    @Cost(1)
    @CountFrom(UsageShown.class)                        // the SDK's result says what's remaining: follow it
    @Stale(after = "10m")
    EventOdds odds(String event, @CostEach List<String> markets, @CostEach List<String> regions);

    Live live(long id);

    Stats stats(long id);

    MatchEvent event(long id, int n);
}
```

<sub>Example: [Football Scores API](#example)</sub>

##### Annotations

| Annotation | What it says | Default |
|---|---|---|
| `@Cost(1)` | what one call costs, before it's sent; on the interface, every method without its own ([any rule](#each-calls-values)) | learnt from the API's headers; 1 until then |
| `@CostEach` | on a parameter: the cost multiplies by its items (a list's size, a comma-separated text's parts, a number) | – |
| `@CountFrom(UsageShown.class)` | your class reads the API's remaining count from a response, so Steward's count follows it (only if the SDK shows it) | Steward counts each call at its `@Cost` |
| `@RunsAt(OPTIONAL)` | the [priority](#priorities) its calls run at (`OPTIONAL` by static import from `Priority`) | `NORMAL` |
| `@Pages(param = "page", atMost = 5, until = LastResultsPage.class)` | it comes a page at a time, until your class says the response was the last; `expect = SeasonSaved.class`: how many pages your class expects a call to take (empty: not known), counted before what Steward has learnt or `atMost` | one page |
| `@Stale(after = "6h")` | how long after it's fetched its data goes stale and it's due again: a duration or `forever` | always due |
| `@Stale(on = GameFinished.class)` | the [actions](#actions) it goes stale on; `now = true`: fetched straight away | never by an action |
| `@Describe(what, why, group)` | how its calls read in [lists of calls](#breakdown) | its name and values |
| `@Spends("scores-api")` | on the interface: the [allowance](#allowances) its calls spend | – (required) |

<!-- /code-tabs -->

An SDK sends each request itself and gives you back only the result, so Steward never sees the API's usage headers.
It counts each call at the endpoint's `@Cost` instead (1 if there's none). If the SDK's results do include the API's
count, such as a `usage()` with what's remaining, point `@CountFrom` at it (as on `odds` above), and Steward's count
follows the API's.

##### Implement It

Implement it with your own class, calling the SDK:

```java
class SdkScoresApi implements ScoresApi {
    private final ScoresSdk sdk;                           // stands in for the API's own SDK

    SdkScoresApi(ScoresSdk sdk) { this.sdk = sdk; }

    public List<Fixture> fixtures(String league) { return sdk.fixtures(league); }
    public Results results(String league, int page) { return sdk.results(league, page); }
    public Squad squad(long id) { return sdk.squad(id); }
    public EventOdds odds(String event, List<String> markets, List<String> regions) { return sdk.odds(event, markets, regions); }
    public Live live(long id) { return sdk.live(id); }
    public Stats stats(long id) { return sdk.stats(id); }
    public MatchEvent event(long id, int n) { return sdk.event(id, n); }
}
```

<sub>Example: [Football Scores API](#example)</sub>

##### Register It

<!-- tabs: on the docs site, these are tabs -->

###### In Spring Boot

Make your class a bean. Steward wraps it, so the `ScoresApi` your code is given is Steward's:

```java
@Bean
ScoresApi scoresApi(ScoresSdk sdk) {
    return new SdkScoresApi(sdk);
}
```

<sub>Example: [Football Scores API](#example)</sub>

###### Without Spring Boot

Create `StewardEndpoints` once, then register your class and use what it returns:

```java
StewardEndpoints endpoints = new StewardEndpoints(steward);                                                    // once, for every API
ScoresApi scoresApi = endpoints.register(ScoresApi.class, new SdkScoresApi(new ScoresSdk()));  // use this, not your class
```

<sub>Example: [Football Scores API](#example)</sub>

Your app needs nothing from Spring.

<!-- /tabs -->

##### Call It

```java
List<Fixture> fixtures = scoresApi.fixtures("PL");
EventOdds odds = scoresApi.odds("ev-123", List.of("h2h"), List.of("uk"));
MatchEvent event = scoresApi.event(9001, 3);
```

<sub>Example: [Football Scores API](#example)</sub>

For a one-off call you don't want to define, `steward.spend` checks and counts it:

```java
EventOdds odds = steward.spend("scores-api").cost(2).priority(Priority.OPTIONAL).run(() -> sdk.odds("ev-1", markets, regions));
List<Fixture> found = steward.spend("scores-api").costAtMost(1)
        .run(() -> sdk.search("Arsenal"), r -> r.isEmpty() ? 0 : 1);     // the cost from the response: nothing when empty
```

<sub>Example: [Football Scores API](#example)</sub>

In Spring Boot, `@Spends(value = "scores-api", cost = 2)` on a bean's method does the same (`@Spends("scores-api")`
for 1).

<!-- /tabs -->


### Allowances

An allowance is how much you may use of one API, such as 1,000
calls a day, and Steward checks every call against it. Declare one for each: in `application.yaml`, as a Spring bean
or as a plain Java class. All three have the same options, listed beside each. Only a usage check that needs something
from outside your configuration, such as a key kept in your app's database, needs a class.

<!-- tabs: on the docs site, these are tabs -->

#### In application.yaml

The simplest way, with no code (Spring Boot only). Under `steward.allowances`, by its name:

<!-- code-tabs -->

```yaml
steward:
  allowances:
    scores-api:                  # its name, used everywhere else
      label: Football Scores API
      limit: 1000                # a day: the fallback until the API says its own
      period: day                # starts again at midnight UTC
      reserve: 50                # only essential work may spend these
      headers: x-ratelimit       # where its responses say what's remaining
      stale-if-low: 24h          # only the reserve left: a due read uses what's saved, up to a day old
```

<sub>Example: [Football Scores API](#example)</sub>

##### Options

| In `application.yaml` | What it sets | Required | Default |
|---|---|---|---|
| `ask-above` | [check with the person](#asking-first) before work costing more than this share of what's remaining | no | 0.1 (10%) |
| `charges` | [which responses cost](#which-responses-cost), when its headers don't say: `always`, `not-for-errors`, `not-for-empty`, `only-with-data` | no | `always` |
| `fetch` (`path`, `stale-after`) | overrides endpoints' [`@Stale(after)`](#when-its-due) by path, without a rebuild; first match wins: a duration or `forever` | no | none: each endpoint's `@Stale(after)` |
| `headers` | the [usage headers](#usage-headers) its responses say what's remaining in: `x-ratelimit`, `ietf`, `ietf-structured` | no | none: Steward counts |
| `label`, `unit` | how it's shown: "Football Scores API"; "calls", "credits" | no | the name; "calls" |
| `limit`, `period` | how many, and how often it starts again (`day`, `month`) | yes | – |
| `mode` | [`individual`](#modes) (one person's or app's key) or [`pooled`](#pooled-allowances) (one key for everyone) | no | `individual` |
| `optional-floor` | optional work stops below this share of the limit | no | 0.3 (30%) |
| `pace` | a [speed limit](#rate-limits) too, e.g. `10/minute` | no | none |
| `pace-wait` | the longest a call waits for a free slot | no | a minute |
| `per-user-limit`, `per-user-period` | pooled: each person's ceiling and how often it starts again, e.g. 50 a day | no | none |
| `recheck-after` | how old the API's number may get before the usage check is asked again | no | 15 minutes |
| `remaining-header`, `limit-header`, `used-header`, `cost-header` | the API's [own header names](#its-own-header-names) | no | none |
| `reserve` | kept spare: only essential work may spend it | no | 0 |
| `stale-if-low` | when only the reserve is left, how old saved data a due [read](#reading) may use rather than refusing | no | never |
| `steward.allowances.<name>` | its name, used everywhere else | yes | – |
| `usage-cost` | what one usage check costs, counted each time | no | 0 |
| `usage-url` | the API's usage endpoint, asked for [its own count](#usage-check); a class when it needs a key from outside configuration | no | none |
| `used-up-status`, `used-up-retry-after` | which responses mean the API [refused a call](#when-the-api-refuses-a-call) as used up | no | 429, over 60s |

<!-- /code-tabs -->

#### As A Spring Bean

A class that implements `StewardAllowance`, overriding what it needs, made a bean with `@Component`:

<!-- code-tabs -->

```java
@Component
class ScoresAllowance implements StewardAllowance {
    public String resource() { return "scores-api"; }               // its name, used everywhere else
    public String label() { return "Football Scores API"; }
    public long limit() { return 1000; }                            // a day: the fallback until the API says its own
    public Period period() { return Period.DAY; }                   // starts again at midnight UTC
    public long reserve() { return 50; }                            // only essential work may spend these
    public Headers headers() { return Headers.X_RATELIMIT; }        // where its responses say what's remaining
    public Duration staleIfLow() { return Duration.ofHours(24); }   // only the reserve left: what's saved, up to a day old
}
```

<sub>Example: [Football Scores API](#example)</sub>

##### Methods

| Method | What it sets | Required | Default |
|---|---|---|---|
| `askAbove()` | [check with the person](#asking-first) before work costing more than this share of what's remaining | no | 0.1 (10%) |
| `charges()` | [which responses cost](#which-responses-cost), when its headers don't say: `always`, `not-for-errors`, `not-for-empty`, `only-with-data` | no | `always` |
| `headers()` | the [usage headers](#usage-headers) its responses say what's remaining in: `x-ratelimit`, `ietf`, `ietf-structured` | no | none: Steward counts |
| `Headers.remaining(...)` | the API's [own header names](#its-own-header-names) | no | none |
| `label()`, `unit()` | how it's shown: "Football Scores API"; "calls", "credits" | no | the name; "calls" |
| `limit()`, `period()` | how many, and how often it starts again (`day`, `month`) | yes | – |
| `mode()` | [`individual`](#modes) (one person's or app's key) or [`pooled`](#pooled-allowances) (one key for everyone) | no | `individual` |
| `optionalFloor()` | optional work stops below this share of the limit | no | 0.3 (30%) |
| `pace()` | a [speed limit](#rate-limits) too, e.g. `10/minute` | no | none |
| `pace().waitingAtMost(...)` | the longest a call waits for a free slot | no | a minute |
| `perUser()` | pooled: each person's ceiling and how often it starts again, e.g. 50 a day | no | none |
| `recheckAfter()` | how old the API's number may get before the usage check is asked again | no | 15 minutes |
| `reserve()` | kept spare: only essential work may spend it | no | 0 |
| `resource()` | its name, used everywhere else | yes | – |
| `staleAfter()` | overrides endpoints' [`@Stale(after)`](#when-its-due) by path, without a rebuild; first match wins: a duration or `forever` | no | none: each endpoint's `@Stale(after)` |
| `staleIfLow()` | when only the reserve is left, how old saved data a due [read](#reading) may use rather than refusing | no | never |
| `usage()` | the API's usage endpoint, asked for [its own count](#usage-check); a class when it needs a key from outside configuration | no | none |
| `usageCost()` | what one usage check costs, counted each time | no | 0 |
| `usedUp(status, retryAfter)` | which responses mean the API [refused a call](#when-the-api-refuses-a-call) as used up | no | 429, over 60s |

<!-- /code-tabs -->

#### As A Plain Java Class

In plain Java, Dropwizard, Quarkus or any other app without Spring: the same class without `@Component`. Create
Steward with it once, and keep it for the app's life:

<!-- code-tabs -->

```java
class ScoresAllowance implements StewardAllowance {
    public String resource() { return "scores-api"; }               // its name, used everywhere else
    public String label() { return "Football Scores API"; }
    public long limit() { return 1000; }                            // a day: the fallback until the API says its own
    public Period period() { return Period.DAY; }                   // starts again at midnight UTC
    public long reserve() { return 50; }                            // only essential work may spend these
    public Headers headers() { return Headers.X_RATELIMIT; }        // where its responses say what's remaining
    public Duration staleIfLow() { return Duration.ofHours(24); }   // only the reserve left: what's saved, up to a day old
}

JdbcAllowanceStore store = new JdbcAllowanceStore(dataSource);   // where the count is kept (Storage), or
store.createTable();                                              //   new MemoryAllowanceStore()
Steward steward = new Steward(List.of(new ScoresAllowance()), store);
```

<sub>Example: [Football Scores API](#example)</sub>

##### Methods

| Method | What it sets | Required | Default |
|---|---|---|---|
| `askAbove()` | [check with the person](#asking-first) before work costing more than this share of what's remaining | no | 0.1 (10%) |
| `charges()` | [which responses cost](#which-responses-cost), when its headers don't say: `always`, `not-for-errors`, `not-for-empty`, `only-with-data` | no | `always` |
| `headers()` | the [usage headers](#usage-headers) its responses say what's remaining in: `x-ratelimit`, `ietf`, `ietf-structured` | no | none: Steward counts |
| `Headers.remaining(...)` | the API's [own header names](#its-own-header-names) | no | none |
| `label()`, `unit()` | how it's shown: "Football Scores API"; "calls", "credits" | no | the name; "calls" |
| `limit()`, `period()` | how many, and how often it starts again (`day`, `month`) | yes | – |
| `mode()` | [`individual`](#modes) (one person's or app's key) or [`pooled`](#pooled-allowances) (one key for everyone) | no | `individual` |
| `optionalFloor()` | optional work stops below this share of the limit | no | 0.3 (30%) |
| `pace()` | a [speed limit](#rate-limits) too, e.g. `10/minute` | no | none |
| `pace().waitingAtMost(...)` | the longest a call waits for a free slot | no | a minute |
| `perUser()` | pooled: each person's ceiling and how often it starts again, e.g. 50 a day | no | none |
| `recheckAfter()` | how old the API's number may get before the usage check is asked again | no | 15 minutes |
| `reserve()` | kept spare: only essential work may spend it | no | 0 |
| `resource()` | its name, used everywhere else | yes | – |
| `staleAfter()` | overrides endpoints' [`@Stale(after)`](#when-its-due) by path, without a rebuild; first match wins: a duration or `forever` | no | none: each endpoint's `@Stale(after)` |
| `staleIfLow()` | when only the reserve is left, how old saved data a due [read](#reading) may use rather than refusing | no | never |
| `usage()` | the API's usage endpoint, asked for [its own count](#usage-check); a class when it needs a key from outside configuration | no | none |
| `usageCost()` | what one usage check costs, counted each time | no | 0 |
| `usedUp(status, retryAfter)` | which responses mean the API [refused a call](#when-the-api-refuses-a-call) as used up | no | 429, over 60s |

<!-- /code-tabs -->

This `steward` is the one the [endpoints](#endpoints) are given (Without Spring Boot). Without Spring there's
no `application.yaml`, `@Spends`, 503 or Actuator endpoint: one of Steward's [limitations](#limitations).

<!-- /tabs -->

`headers` is where the API's responses say what's remaining, so Steward's count matches the API's. Check which your API
sends in [Usage Headers](#usage-headers). An allowance is about the whole API: what's
true of one endpoint, such as what it costs or when its data goes stale, is on the endpoint
([Fetch](#fetch)).

### Usage Headers

Many APIs say in every response how much is remaining, in its HTTP headers. Steward reads them, so its count matches the
API's. Without them, Steward counts each call itself, which can [drift](#when-the-count-can-drift) from the API's
count.

#### Which Headers

Check your API's documentation for which it sends, and set `headers` on its [allowance](#allowances):

| In `application.yaml` | In a class | What the API sends |
|---|---|---|
| `x-ratelimit` | `Headers.X_RATELIMIT` | `X-RateLimit-Remaining`, `-Limit`, `-Reset`: a convention many APIs follow (GitHub's, for one), not a formal standard |
| `ietf-structured` | `Headers.IETF_STRUCTURED` | `RateLimit: "default";r=15;t=23`: the IETF's draft standard in its current form |
| `ietf` | `Headers.IETF` | `RateLimit-Remaining`, `-Limit`, `-Reset`: the draft's earlier form |
| `none` (default) | `Headers.NONE` | nothing: Steward counts each call itself |

Name the headers for the **day's or month's** allowance, not a per-minute [rate limit](#rate-limits)'s.

#### Its Own Header Names

An API with its own names: name each one it sends. Every part is optional.

<!-- tabs: on the docs site, these are tabs -->

##### In application.yaml

<!-- code-tabs -->

```yaml
steward:
  allowances:
    scores-api:
      remaining-header: x-calls-remaining    # what's remaining
      limit-header: x-calls-limit  # the limit
      used-header: x-calls-used    # or what's used: limit = remaining + used
      cost-header: x-call-cost     # what this one call cost
      reset-header: x-calls-reset  # when it starts again ...
      reset-format: epoch-seconds  # ... as epoch-seconds, seconds-from-now or iso-8601
```

<sub>Example: [Football Scores API](#example)</sub>

###### Options

| In `application.yaml` | What it sets | Required | Default |
|---|---|---|---|
| `headers` | which standard headers it sends: `x-ratelimit`, `ietf`, `ietf-structured`, `none` | no | `none`: Steward counts |
| `remaining-header`, `limit-header`, `used-header`, `cost-header` | its own header names | no | none |
| `reset-header`, `reset-format` | the header saying when it starts again, and its format: `epoch-seconds`, `seconds-from-now`, `iso-8601` | no | none; `epoch-seconds` |

<!-- /code-tabs -->

##### In A Class

<!-- code-tabs -->

```java
public Headers headers() {
    return Headers.remaining("x-calls-remaining")                                   // what's remaining
            .withLimit("x-calls-limit")                                   // the limit
            .withUsed("x-calls-used")                                     // or what's used: limit = remaining + used
            .withReset("x-calls-reset", Headers.Reset.EPOCH_SECONDS)      // when it starts again
            .withCost("x-call-cost");                                     // what this one call cost
}
```

<sub>Example: [Football Scores API](#example)</sub>

###### Methods

| Method | What it sets | Required | Default |
|---|---|---|---|
| `.withReset(name, Headers.Reset...)` | the header saying when it starts again, and its format: `epoch-seconds`, `seconds-from-now`, `iso-8601` | no | none; `epoch-seconds` |
| `headers()` | which standard headers it sends: `x-ratelimit`, `ietf`, `ietf-structured`, `none` | no | `none`: Steward counts |
| `Headers.remaining(...)`, `.withLimit`, `.withUsed`, `.withCost` | its own header names | no | none |

<!-- /code-tabs -->

`Headers.Reset` is `EPOCH_SECONDS`, `SECONDS_FROM_NOW` or `ISO_8601`.

<!-- /tabs -->

An API that reports what's remaining and used, but not the limit, names both: the limit is the two added up.

#### Not In A Header

Some APIs say what's remaining in the response body instead. The interceptor can't see the body, so pass the numbers on
yourself; Steward treats them exactly like headers:

```java
Fixtures f = scores.get().uri("/fixtures/{league}", "PL").retrieve().body(Fixtures.class);
steward.hooks().said("scores-api", f.rateLimit().remaining(), f.rateLimit().limit(), f.rateLimit().resetsAt());
```

<sub>Example: [Football Scores API](#example)</sub>

An API that says nothing in its responses can still have a [usage endpoint](#allowances), or
Steward counts the calls itself.

### Usage Check

Some APIs have an endpoint that says how much is remaining, such as the example's `GET /usage`. Steward asks it to put
its own count right. Give the allowance its address, or a class that asks it:

<!-- tabs: on the docs site, these are tabs -->

#### In application.yaml

Its address; Steward sends a GET there (not counted as a call) and reads the response with the allowance's own
headers:

<!-- code-tabs -->

```yaml
steward:
  allowances:
    scores-api:
      headers: x-ratelimit
      usage-url: https://api.football-scores.example/usage
```

<sub>Example: [Football Scores API](#example)</sub>

##### Options

| In `application.yaml` | What it sets | Required | Default |
|---|---|---|---|
| `recheck-after` | how old the API's number may get before the usage check is asked again | no | 15 minutes |
| `steward.catch-up-on-start` | ask each API's usage check at start-up; `false` in tests | no | `true` |
| `usage-cost` | what one usage check costs, counted each time | no | 0 |
| `usage-url` | the API's usage endpoint, asked for its own count | no | none |

<!-- /code-tabs -->

#### In A Class

For a check that needs more, such as a key kept in your app's database, with a client that isn't connected to
Steward (the check isn't a call):

<!-- code-tabs -->

```java
public Count usage() {
    Usage u = usageClient.get().uri("/usage").retrieve().body(Usage.class);   // GET /usage: what the API says is remaining
    return new Count(u.remaining(), u.limit(), u.resetsAt());
}
```

<sub>Example: [Football Scores API](#example)</sub>

##### Methods

| Method | What it sets | Required | Default |
|---|---|---|---|
| `recheckAfter()` | how old the API's number may get before the usage check is asked again | no | 15 minutes |
| `usage()` | the API's usage endpoint, asked for its own count | no | none |
| `usageCost()` | what one usage check costs, counted each time | no | 0 |

<!-- /code-tabs -->

<!-- /tabs -->

Steward asks the usage check:

- **At start-up** – when it keeps its count in memory and doesn't know (`steward.catch-up-on-start: false` turns
  this off, for tests).
- **When the API refuses a call.**
- **Before a decision** (a call, an estimate, how many more fit, spare capacity, a plan) – once the API's own number
  is older than `recheckAfter()`: 15 minutes by default.

It never asks for a plain read (`now`, `all`, `available`), or while responses keep bringing the API's number. If the
API bills past its free amount rather than refusing, make `recheckAfter()` a minute or two, as long as its usage check
is free.

The limit you declare works the same way: it's the fallback until the API says its own, in its headers or its usage
check. Buy a bigger plan, and Steward follows the API.

### Rate Limits

Some APIs limit speed as well as the total: 1,000 a day **and** 10 a minute. Declare it on the allowance:

<!-- tabs: on the docs site, these are tabs -->

#### In application.yaml

<!-- code-tabs -->

```yaml
steward:
  allowances:
    scores-api:
      pace: 10/minute            # default: none
```

<sub>Example: [Football Scores API](#example)</sub>

##### Options

| In `application.yaml` | What it sets | Required | Default |
|---|---|---|---|
| `pace` | a speed limit as well as the total (such as `10/minute`, `2/second`; `Pace.perMinute(10)`) | no | none |
| `pace-wait` | the longest a call waits for a free slot (such as `5s`) | no | a minute |

<!-- /code-tabs -->

#### In A Class

<!-- code-tabs -->

```java
public Pace pace() { return Pace.perMinute(10); }   // default: none
```

<sub>Example: [Football Scores API](#example)</sub>

##### Methods

| Method | What it sets | Required | Default |
|---|---|---|---|
| `.waitingAtMost(Duration)` | the longest a call waits for a free slot (such as `5s`) | no | a minute |
| `pace()` | a speed limit as well as the total (such as `10/minute`, `2/second`; `Pace.perMinute(10)`) | no | none |

<!-- /code-tabs -->

<!-- /tabs -->

A call past the pace waits for the next free slot, up to a minute. One that would wait longer is refused:

```
Too fast: 10 calls a minute, the next can go in 40 s
```

- **Shorter waits** – `Pace.perMinute(10).waitingAtMost(Duration.ofSeconds(5))`.
- **Per second** – `Pace.perSecond(2)`.

It's a simple window, for one app. For bursts, several windows or retries, use a rate limiter such as Bucket4j
beside Steward.

### Which Responses Cost

If the API says what a call cost (in its headers), Steward uses that. If not, every response counts as your estimated
cost, unless you say which responses are free:

<!-- tabs: on the docs site, these are tabs -->

#### In application.yaml

<!-- code-tabs -->

```yaml
steward:
  allowances:
    scores-api:
      charges: not-for-empty     # empty responses (204, or no body) are free
```

<sub>Example: [Football Scores API](#example)</sub>

##### Options

| In `application.yaml` | What it sets | Required | Default |
|---|---|---|---|
| `charges` | which responses cost: `always`, `not-for-errors`, `not-for-empty`, `only-with-data` | no | `always` |

<!-- /code-tabs -->

#### In A Class

<!-- code-tabs -->

```java
public Charges charges() { return Charges.NOT_FOR_EMPTY; }
```

<sub>Example: [Football Scores API](#example)</sub>

##### Methods

| Method | What it sets | Required | Default |
|---|---|---|---|
| `charges()` | which responses cost: `always`, `not-for-errors`, `not-for-empty`, `only-with-data` | no | `always` |

<!-- /code-tabs -->

<!-- /tabs -->

- **`ALWAYS`** (default) – every response costs.
- **`NOT_FOR_ERRORS`** – errors (4xx, 5xx) are free.
- **`NOT_FOR_EMPTY`** – empty responses (204, or no body) are free.
- **`ONLY_WITH_DATA`** – errors and empty responses are free.

When only your app can tell, count from the response:

```java
steward.spend("scores-api").costAtMost(1).run(() -> client.results(team), r -> r.isEmpty() ? 0 : 1);
```

<sub>Example: [Football Scores API](#example)</sub>

A `429 Too Many Requests` never counts: the call was refused, not used.

### When The API Refuses A Call

Sometimes Steward thinks there's room and the API says no: another app used the rest, or the count drifted. Steward
doesn't count the refused call, and puts its count right straight away:

1. **From the refusal's usage headers** – if it has them.
2. **Else from the usage check** – if there is one.
3. **Else by sending nothing** – until the refusal's `Retry-After`, or the reset.

Which responses mean "used up" is the allowance's to say. By default it's a `429` whose `Retry-After` is more than a
minute away (a shorter one is a [rate limit](#rate-limits)'s). An API that says it differently names it:

<!-- tabs: on the docs site, these are tabs -->

#### In application.yaml

<!-- code-tabs -->

```yaml
steward:
  allowances:
    scores-api:
      used-up-status: 401        # an API that answers 401
      used-up-retry-after: 0s    # whatever its Retry-After
```

<sub>Example: [Football Scores API](#example)</sub>

##### Options

| In `application.yaml` | What it sets | Required | Default |
|---|---|---|---|
| `used-up-status`, `used-up-retry-after` | which responses mean the API refused a call as used up (such as `401`, `0s`: any `Retry-After`) | no | 429, over 60s |

<!-- /code-tabs -->

#### In A Class

<!-- code-tabs -->

```java
public boolean usedUp(int status, Long retryAfterSeconds) { return status == 401; }   // an API that answers 401
```

<sub>Example: [Football Scores API](#example)</sub>

##### Methods

| Method | What it sets | Required | Default |
|---|---|---|---|
| `usedUp(status, retryAfter)` | which responses mean the API refused a call as used up (such as `401`, `0s`: any `Retry-After`) | no | 429, over 60s |

<!-- /code-tabs -->

<!-- /tabs -->

### Storage

Where Steward keeps its count of what's been spent:

- **[In Your Database](#in-your-database)** – survives a restart. The default when the app has one.
- **[In Memory](#in-memory)** – nothing to set up, but a restart forgets.
- **[Somewhere Else](#somewhere-else)** – Redis, a file, another service.

Pick one with `steward.store` in `application.yaml`, or, [without Spring](#as-a-plain-java-class), pass it to
`new Steward(...)`.

#### In Your Database

<!-- tabs: on the docs site, these are tabs -->

##### In application.yaml

<!-- code-tabs -->

```yaml
steward:
  store: database
```

###### Options

| In `application.yaml` | What it sets | Required | Default |
|---|---|---|---|
| `steward.create-tables` | Steward makes its own tables; `false` if your migrations do | no | `true` |
| `steward.store` | where the count is kept: `database` or `memory` | no | the database, if there is one |

<!-- /code-tabs -->

##### Without Spring

<!-- code-tabs -->

```java
JdbcAllowanceStore store = new JdbcAllowanceStore(dataSource);   // any DataSource
store.createTable();                                              // its tables, if they aren't there
Steward steward = new Steward(allowances, store);
```

###### Methods

| Method | What it sets | Required | Default |
|---|---|---|---|
| `new JdbcAllowanceStore(dataSource)`, `new MemoryAllowanceStore()` | where the count is kept: `database` or `memory` | no | the database, if there is one |
| `store.createTable()` | Steward makes its own tables; `false` if your migrations do | no | `true` |

<!-- /code-tabs -->

<!-- /tabs -->

Steward makes its tables itself at start-up, if they aren't there:

- **`steward_allowance`** – one row per allowance.
- **`steward_run`** – what each run of an action cost, for the actual cost.
- **`steward_share`** – each person's spend on a pooled allowance this period (an id the app passes, not personal data).
- **`steward_period`** – each period as it ended (spent, refused, when it ran out), for the "keeps running out" warning.
- **`steward_fetch`** – when each [endpoint](#endpoints) call was last fetched and saved, so it's due again only after
  it goes stale. The call is kept by name and arguments, such as "ScoresApi.fixtures(PL)", never with an API key: a
  parameter named like a key is left out.

They're in `steward/schema.sql`, in the jar. The SQL is plain (no database-specific upserts) and tested on SQLite. The
schema uses `TEXT` and `INTEGER`, which SQLite and PostgreSQL accept. On a database that wants other types (MySQL,
Oracle), make the tables with [your own migrations](#your-own-migrations-flyway-liquibase).

#### In Memory

<!-- tabs: on the docs site, these are tabs -->

##### In application.yaml

<!-- code-tabs -->

```yaml
steward:
  store: memory
```

###### Options

| In `application.yaml` | What it sets | Required | Default |
|---|---|---|---|
| `steward.store` | where the count is kept: `database` or `memory` | no | the database, if there is one |

<!-- /code-tabs -->

##### Without Spring

<!-- code-tabs -->

```java
Steward steward = new Steward(allowances, new MemoryAllowanceStore());
```

###### Methods

| Method | What it sets | Required | Default |
|---|---|---|---|
| `new JdbcAllowanceStore(dataSource)`, `new MemoryAllowanceStore()` | where the count is kept: `database` or `memory` | no | the database, if there is one |

<!-- /code-tabs -->

<!-- /tabs -->

A restart forgets what was spent, so:

- **Steward catches up** from the API's next response, or at start-up if the API has a usage check.
- **Until then, optional work waits.** Normal and essential work go on.

An API that says nothing about what's remaining is safest in the database.

#### Somewhere Else

Give Steward three methods over your storage (Redis, a file, a cloud table), and it keeps everything there: the
count, runs, periods, shares and the fetch log, as text under keys starting `steward/`:

```java
AllowanceStore store = AllowanceStore.of(new AllowanceStore.KeyValue() {
    public String get(String key) { return redis.get(key); }
    public void put(String key, String value) { redis.set(key, value); }
    public void remove(String key) { redis.del(key); }
});
```

Make `store` a bean, or, without Spring, pass it to `new Steward(...)`. A class implementing `AllowanceStore` directly
must keep the fetch log too, or every endpoint call is always due; Steward warns at start-up if it doesn't.

#### Your Own Migrations (Flyway, Liquibase)

Steward makes its tables itself; it doesn't use Flyway or Liquibase. This is only for an app whose own migrations
must be the only thing that changes its database:

1. **Copy** – `steward/schema.sql` from the jar into a migration: `src/main/resources/db/migration/V7__steward.sql`.
2. **Turn Steward's off** – so it doesn't make them:

   ```yaml
   steward:
     create-tables: false
   ```

3. **Test it** – a test that fails if a new Steward adds to its tables, so an upgrade can't slip by:

   ```java
   @Test
   void ourMigrationMakesStewardsTables() throws IOException {
       assertThat(sql("/db/migration/V7__steward.sql")).isEqualTo(sql("/steward/schema.sql"));
   }

   String sql(String file) throws IOException {   // without comments and spacing
       try (InputStream in = getClass().getResourceAsStream(file)) {
           return new String(in.readAllBytes(), UTF_8).replaceAll("--[^\\n]*", "").replaceAll("\\s+", " ").trim();
       }
   }
   ```

When the test fails, add a migration with what's new (`V8__steward_more.sql`) and compare both. Steward only ever adds
tables or columns; it never changes or removes them. 0.12 added `steward_fetch`, its note of when each
[endpoint](#endpoints) call was fetched: if your app ever wipes its data, empty `steward_fetch` too, or those calls
look fresh while their data is gone.

## Usage

Using an API within its allowance: what each call may [spend](#spend), [planning](#plan) work before it runs,
[fetching](#fetch) only what's due, and showing it all on your pages through the [web API](#web-api).

#### How Calls Are Counted

Steward keeps its count right on its own. Read this when the numbers look wrong, or before you rely
on an API that doesn't send usage headers.

##### Where "Remaining" Comes From

Steward takes what's remaining from the best source it has:

- **[Usage Headers](#usage-headers)** (the example sends them) – every response says what's remaining, and Steward keeps that number, whatever
  the API charged for the call. After each call, Steward's count is the API's.
- **No headers** – Steward counts each call itself, from your estimated cost and [`charges()`](#which-responses-cost). That's a guess at
  how the API counts, and it can [drift](#when-the-count-can-drift).
- **The [usage check](#usage-check)** (the example's `GET /usage`) – puts it right.

##### When The Count Can Drift

Steward's count is only as good as what it can see. Where the number comes from after each response:

```mermaid
flowchart TD
    A[A response comes back] --> B{Usage headers?}
    B -->|yes| C["Keep the API's number<br/>(in sync)"]
    B -->|no| D["Count it ourselves:<br/>estimated cost and charges()"]
    D --> E["A guess at how the API counts<br/>(can drift)"]
    E --> F["Put right by the usage check:<br/>asked again when the number is 15 minutes old"]
    F --> C
```

What can put it out of step, and what puts it right:

| What happens | API sends usage headers | API sends none |
|---|---|---|
| The API doesn't charge for some responses (empty, errors, a free endpoint) | in sync: its header says so | drifts, unless `charges()` matches the API's rules |
| A call made without Steward (no interceptor on that client) | put right by the next counted response | put right by the next usage check |
| Another app uses the same key | put right by the next response, with a warning | put right by the next usage check |
| The day or month starts again | in sync | Steward starts again at the declared period |
| A restart, count kept in memory | the next response, or the usage check at start-up | the usage check at start-up |

An API with neither usage headers nor a usage check can only be counted by Steward. Give it the right `charges()`,
and keep its key to this app.

##### A Jump In The Count

When the API's count falls well beyond what Steward counted since its last response (more than 10, or 5% of the
limit), Steward warns and logs it:

```
The API's count fell 100 more than our 1 call since its last response: is another app using this key?
```

The usual cause is the same key in another program: a laptop and a server, a test script, a colleague. Give each its
own key if the API allows.

### Spend

What happens to each call: the priority it runs at, what's left, sharing one key, and what to do when a call is
refused. The numbers are the football app part way through a day: 952 of its 1,000 calls remaining, 50 of them kept
spare.

### Priorities

Run work at a priority, and when a limit runs low the less important work stops first: what a person is waiting for
goes on, background work waits.

After a restart with the count kept in memory, optional work waits until Steward has heard the API's own count (from a
response's headers or the [usage check](#usage-check)): until then it can't know how much is really left. In tests, use
[`Steward.forTests`](#testing).

```java
Steward.at(Priority.ESSENTIAL, () -> liveScore(matchId));    // GET /matches/{id}/live: may spend the 50 kept spare
Steward.at(Priority.OPTIONAL, () -> loadLastSeason("PL"));   // GET /results pages: stops once 30% is remaining
```

<sub>Example: [Football Scores API](#example)</sub>

Every call made inside `Steward.at(...)`, however deep in your code, is checked at that priority. Calls outside it
are `NORMAL`.

- **`ESSENTIAL`** – goes while anything's remaining, the reserve too. What a person is waiting for right now.
- **`NORMAL`** (default) – goes while more than the reserve is remaining. Everyday work.
- **`OPTIONAL`** – goes while more than 30% is remaining. Work that can wait, such as a one-off backfill.

With 1,000 a day, 50 kept spare and optional work stopping at 30%, each priority may spend down to its own line:

```mermaid
flowchart LR
    A["1,000 remaining"] -->|optional work stops at 300| B["300 remaining"]
    B -->|normal work stops at 50| C["50 remaining: the reserve"]
    C -->|only essential work| D["0 remaining"]
```

At 0 Steward stops, even for essential work. It doesn't send calls and wait for the API to refuse them, because some
APIs don't refuse past their free amount: they bill for it (Google Maps Platform, for one). The reserve and the 30%
are set on the [allowance](#allowances) (`reserve`, `optional-floor`).

### Balance

What's been spent and what's remaining. These are Steward's own numbers, kept up to date from every response, so
reading them never calls the API. [Where the count comes from](#how-calls-are-counted) and
[what each warning means](#warnings) are explained elsewhere.

```java
Steward.Balance b = steward.balance("scores-api");
b.remaining();   // 952
b.spent();       // 48
b.available();   // 902: remaining less the reserve
b.resetsAt();    // 2026-12-05T00:00:00Z
b.fromApi();     // true: "remaining" is the API's own count, not Steward's
b.warnings();    // anything that doesn't add up (Warnings)

steward.all();   // every allowance's balance, in the order declared
```

<sub>Example: [Football Scores API](#example)</sub>

To ask the API itself now, call `steward.hooks().catchUp("scores-api")`. It asks the allowance's
[usage endpoint](#usage-check), if it has one, and the next balance shows the API's own count.

#### Spare Capacity

Background work that only needs to run when the calls are there (refreshing data nobody asked for yet, backfilling)
can ask whether now is a good time:

```java
Estimate e = steward.estimate(new LastSeason().times(40));   // a @RunsAt(OPTIONAL) action
if (e.affordable()) loadLastSeason("PL");                    // plenty remaining: go ahead
if (e.useItOrLoseIt()) refreshSquads();                      // lots unused, and the reset is near
```

<sub>Example: [Football Scores API](#example)</sub>

- **`affordable()`** – there's enough remaining at its priority.
- **`useItOrLoseIt()`** – lots is unused and the reset is near: it would go to waste anyway.

#### Usage Level

To show a person how heavy their settings are on an allowance ("High Usage"), give Steward what one run costs and your
own bands, in runs per period, to its [estimate](#estimate). Steward answers the level and a line; the words and colours
are yours.

```java
Level l = steward.estimate(new LiveMatch().every(Duration.ofSeconds(120)).over(Duration.ofHours(2)))
        .level(Level.Bands.of(10, 5));   // a live match: about 132 calls, at a run's likely cost
l.kind();    // MEDIUM (10 or more a day is LOW, 5 or more MEDIUM, fewer HIGH)
l.howMany(); // 7
l.text();    // "about 7 a day at 132 calls each"

steward.estimate("scores-api", 132).level(Level.Bands.of(10, 5));   // the same for a cost you know
```

<sub>Example: [Football Scores API](#example)</sub>

- **A run that costs nothing** is NONE (no usage).
- **`left`** is how many more runs fit in what's left now (its reserve kept): "5 more matches today".
- **Inside `Steward.as`** on a pooled allowance with a per-user limit, it's the person's limit that's covered.

To know whether an allowance will last the period, `steward.forecast("scores-api")` gives when it would run out at the
rate spent so far (`runsOutAt`, null when it lasts or it's too early to tell) and what the period would spend in all.
The same shows as a [warning](#warnings) once it's heading for empty.

### Pooled Allowances

One paid key serves everyone (a hosted app). Mark its allowance pooled, and give each person a ceiling if you want
one:

<!-- tabs: on the docs site, these are tabs -->

#### In application.yaml

<!-- code-tabs -->

```yaml
steward:
  allowances:
    scores-api:
      mode: pooled               # one key for everyone
      per-user-limit: 50         # each person's ceiling ...
      per-user-period: day       # ... a day
  pooled:
    user-from-principal: true    # a web request is its signed-in user's
```

<sub>Example: [Football Scores API](#example)</sub>

##### Options

| In `application.yaml` | What it sets | Required | Default |
|---|---|---|---|
| `mode` | `individual` or `pooled` | no | `individual` |
| `per-user-limit`, `per-user-period` | each person's ceiling and how often it starts again | no | none; the allowance's period |
| `steward.pooled.user-from-principal` | run each web request as its signed-in user | no | `false` |

<!-- /code-tabs -->

#### In A Class

<!-- code-tabs -->

```java
public Mode mode() { return Mode.POOLED; }                         // one key for everyone
public PerUser perUser() { return new PerUser(50, Period.DAY); }   // each person's ceiling: 50 a day
```

<sub>Example: [Football Scores API](#example)</sub>

##### Methods

| Method | What it sets | Required | Default |
|---|---|---|---|
| `mode()` | `individual` or `pooled` | no | `individual` |
| `perUser()` | each person's ceiling and how often it starts again | no | none; the allowance's period |

<!-- /code-tabs -->

<!-- /tabs -->

Then run each person's work as theirs. Work outside `as` (scheduled fetches, data everyone reads) is the pool's:

```java
Steward.as("user-42", () -> scores.refresh(league));   // counts towards the pool and user-42

Steward.Share s = steward.share("scores-api", "user-42");
s.remaining();        // 10 (of their 50 today)
s.available();   // 6: the pool can only give 6 now, so that's what they can do
```

<sub>Example: [Football Scores API](#example)</sub>

- **A ceiling, not a ration** – a person can never use more than the pool can give: what's available inside `as` (and
  so every check, estimate, What Fits and breakdown) is the smaller of what's remaining of their limit and what the pool can
  give.
- **Refusals say which** – "Your share: 50 of 50 calls used today, resets 00:00 UTC", or the pool's usual line.
- **Signed-in users** – in a Spring web app, `steward.pooled.user-from-principal: true` runs each request as its
  signed-in user (the principal's name). Pass an id, never personal data: it's kept in `steward_share`.
- **Only need "N a day each"?** That's a table and a check; you may not need Steward for it. Pooled allowances earn
  their place for keeping the pool in step with the API, priorities across people, and every answer being per person.

### When A Call Is Refused

When the allowance can't take a call at its priority, it throws `Steward.Refused` (an `IllegalStateException`)
where your code made the call, before anything is sent. Its message says why, and `retryAfter()` when it could go:
the reset, the API's `Retry-After`, or the next free slot.

```
1 call needed, 0 remaining (50 kept spare) until it resets
```

#### In A Web Request

Nothing to write: Steward answers `503 Service Unavailable`, with the reason as a Problem Detail (RFC 9457) and a
`Retry-After`, so the page can show it.

```
HTTP/1.1 503 Service Unavailable
Retry-After: 3600
Content-Type: application/problem+json

{"type": "about:blank", "title": "Service Unavailable", "status": 503, "detail": "1 call needed, 0 remaining (50 kept spare) until it resets"}
```

To answer differently, your own handler wins:

```java
@RestControllerAdvice
class ApiLimits {

    @ExceptionHandler(Steward.Refused.class)
    ResponseEntity<String> refused(Steward.Refused e) {
        return ResponseEntity.status(HttpStatus.TOO_MANY_REQUESTS)
                .header(HttpHeaders.RETRY_AFTER, String.valueOf(e.retryAfter().toSeconds()))
                .body("Out of calls for today: " + e.getMessage());
    }
}
```

#### In A Scheduled Job

Catch it, and try again once it could go:

```java
@Scheduled(fixedRate = 30, timeUnit = TimeUnit.MINUTES)
void refresh() {
    try {
        scores.fixtures("PL");
    } catch (Steward.Refused low) {
        log.info("Skipping this refresh: {}", low.getMessage());          // the next run tries again
    }
}
```

<sub>Example: [Football Scores API](#example)</sub>

#### With Endpoints

Often there's nothing to catch. A [read](#reading) that's due but can't be afforded uses what's saved, up to
`stale-if-low` old, and only throws when there's nothing recent enough; a plan's `run()` doesn't throw at all, it
says why it stopped:

```java
StewardEndpoints.Read<List<Fixture>> r = endpoints.call(ScoresApi::fixtures, "PL").readWithInfo(() -> fixtures.findByLeague("PL"));
r.stale();          // true: the allowance was low, so this is the saved copy

Steward.Ran<Integer> ran = steward.plan().add(endpoints.calls(ScoresApi::squad)).run();
ran.stopped();      // "Stopped: 1 call needed, 0 remaining until it resets", or null
```

<sub>Example: [Football Scores API](#example)</sub>

### Plan

Knowing what work costs before doing it: a plan of the work, what goes into it, and what it really cost.

### Plans

The work you're about to do, piece by piece, read before it runs: what it will cost and whether it fits, what it's made
of, or what to ask the person. To check work before starting it, or to show its cost in your app.

A plan starts empty and `add` is the one way in, so it can be built step by step:

<!-- code-tabs -->

```java
Plan plan = steward.plan();
if (settings.fixtures()) plan.add(fixtures);
if (settings.live())     plan.add(new LiveMatch().every(Duration.ofSeconds(seconds)).over(Duration.ofHours(2)));
plan.estimate();
```

<sub>Example: [Football Scores API](#example)</sub>

##### Methods

| Method | Takes | What it does |
|---|---|---|
| `add` | a [job](#jobs), an action on its own (once), or [calls](#calls) | adds work to do now |
| `afterTheReset` | a [job](#jobs), an action on its own (once), or [calls](#calls) | adds work to do after the allowance starts again |
| `all` | – | counts every listed call, not only the due ones |
| `breakdown` | – | reads it piece by piece, and every call, due or not ([Breakdown](#breakdown)) |
| `estimate` | – | whether it's affordable, what it costs, how many times it fits, and the choices to put to the person ([Estimate](#estimate), [Asking First](#asking-first)) |

<!-- /code-tabs -->

Reading a plan is free: it never spends anything. If Steward's number is more than 15 minutes old, it may first ask
the API's [usage endpoint](#usage-check). Most APIs don't count that against the allowance, but check
yours, and set [`usage-cost`](#allowances) if it does.

Read it four ways:

<!-- tabs: on the docs site, these are tabs -->

#### Estimate

<!-- code-tabs -->

```java
steward.plan().add(new Fixtures().times(5)).estimate().text();           // "5 calls · 902 remaining · fits 180 times"
steward.plan().add(new LastSeason().times(40)).estimate().text();       // "up to 40 calls · 652 remaining · fits 16 times"
steward.plan().add(new LiveMatch().every(Duration.ofSeconds(120)).over(Duration.ofHours(2)))
        .estimate().text();                                        // "about 132 calls · 902 remaining · fits 6 times"
```

<sub>Example: [Football Scores API](#example)</sub>

##### Methods

| Method | What it gives |
|---|---|
| `affordable()` | whether all of it fits now, the next period's part and the optional part too |
| `text()` | its line: one job's, such as "about 132 calls · 902 remaining · fits 6 times", or several jobs' together, such as "309 calls · fits · 593 to spare" |
| `cost()` | what it costs now (all-or-nothing work at its most, step-by-step work at its likely cost) |
| `likely()`, `most()` | what it's likely to cost, and the most lately ([actual cost](#actual-cost)) |
| `upTo()` | whether its count is a most ("up to") |
| `howMany()` | how many times it fits in what's remaining (0: it doesn't) |
| `remaining()` | what's remaining to it now, at its priority |
| `afterTheReset()`, `optional()` | what it costs after the reset, and how much of it is optional |
| `ask()`, `why()`, `choices()` | whether to check with the person first, why, and their choices ([Asking First](#asking-first)) |
| `useItOrLoseIt()` | lots is unused and the reset is near ([Spare Capacity](#spare-capacity)) |
| `level(bands)` | how heavy one run is ([Usage Level](#usage-level)) |
| `usage()` | the allowance now |

<!-- /code-tabs -->

- **"About"** – the [actual cost](#actual-cost) of recent runs. **"Up to"** – a ranged action, at its most.
- **Fits N times** – how many more times it fits in what's remaining at its priority, also `estimate().howMany()`.
- **One job** – `steward.estimate(work)` is `steward.plan().add(work).estimate()`; `steward.estimate("scores-api", 12)` for a cost with no action behind it.
- **Doesn't fit** – it reads "1000 calls needed, 902 remaining until it resets", `affordable()` is `false` and `howMany()` 0.

##### A Day's Work

Add every job to the same plan to check they all fit together:

```java
steward.plan()
        .add(new Fixtures().times(5))
        .add(new LastSeason().times(40))
        .add(new LiveMatch().every(Duration.ofSeconds(120)).over(Duration.ofHours(2)))
        .add(new LiveMatch().every(Duration.ofSeconds(120)).over(Duration.ofHours(2)))
        .estimate().text();   // "309 calls · fits · 593 to spare"
```

<sub>Example: [Football Scores API](#example)</sub>

Work that will run after the allowance starts again counts against the next period, not this one:

```java
steward.plan()
        .add(new Fixtures().times(5))
        .afterTheReset(new LastSeason().times(40))   // tonight's backfill, after midnight UTC
        .estimate().afterTheReset();            // 40: checked against tomorrow's 950
```

<sub>Example: [Football Scores API](#example)</sub>

Every job in a plan must be on the same allowance; the same estimate says whether to [ask the person first](#asking-first).

#### Breakdown

`breakdown()` reads the plan piece by piece, in the order added, for a person who wants to see what makes up a cost:

```java
steward.plan()
        .add(fixtures)                                                               // calls: 3 listed, 2 due
        .add(new LiveMatch().every(Duration.ofSeconds(120)).over(Duration.ofHours(2)))   // a job
        .breakdown();
// fixtures     2 calls (2 due of 3)   1. Premier League · fixtures, 2. Championship · fixtures,
//                                     FA Cup · fixtures (not due: saved today)
// live-match   about 132 calls (60)   no calls listed: none are known in advance
```

<sub>Example: [Football Scores API](#example)</sub>

- **[Calls](#calls)** – every call, the due ones numbered and the others with why not; after `all()`, all of them.
- **A job or an action** – its count and cost, with no calls.
- **After the reset** – its cost line says so: "40 calls after the reset".

Each piece is the same answer [calls](#calls) give on their own (`Calls.Answer`), so whatever shows one can show a
plan's. Like every read of a plan, it makes no calls and holds nothing.

An endpoint's calls read as its name and values ("ScoresApi.results(PL)") until you say how they should read, with
`@Describe` and a `CallNames` bean for the values' names:

```java
@Stale(on = GameFinished.class)
@Describe(what = "results", why = "scores for form and the model", group = "league")
Results results(@PathVariable String league, @RequestParam int page);

@Bean
CallNames names() { return (param, value) -> param.equals("league") ? leagues.name((String) value) : null; }   // null: as it is
```

<sub>Example: [Football Scores API](#example)</sub>

Its calls then read "Premier League · results", grouped under Premier League, and one that isn't due says why:
"fetched 2 h ago", or "waiting for GameFinished". Without Spring Boot, `endpoints.useNames(names)`.

- **Your own reason** – `@Describe(notDue = "no game finished since the last refresh")` replaces Steward's.
- **Your own groups** – `CallNames.group(param, value)` names the group a value falls under, such as a team's next
  kick-off ("Playing Sat 20 Dec"); without it, the group is the value's name.

#### Asking First

Before costly work, whether it should be confirmed first, why, and the choices, including something smaller if the
whole job won't fit: the same [estimate](#estimate), read for the person.

```java
Estimate e = steward.estimate(new LiveMatch().every(Duration.ofSeconds(120)).over(Duration.ofHours(2)));
e.ask();       // true
e.why();       // "about 132 calls is 15% of the 902 remaining"
e.choices();   // "about 132 calls · 902 remaining"
               // "Not now: starts again at 00:00 UTC"
```

<sub>Example: [Football Scores API](#example)</sub>

It asks when:

- **It doesn't fit** – at the work's priority.
- **It crosses a line** – it would spend the reserve, or take what's remaining below where optional work stops.
- **It costs a lot** – more than 10% of what's remaining (the allowance's [`ask-above`](#allowances); 0 asks every time).

Otherwise `ask()` is false, and the one choice is all of it. The choices:

- **`ALL`** – when it fits: "about 132 calls · 902 remaining".
- **`WHAT_FITS`** – when an "up to" or step-by-step job doesn't fit whole: "20 of the 40 · 20 calls". For several jobs,
  their parts in order (optional ones last), cutting down the one that can be: "902 calls · squads 302 of the 500".
- **`IMPORTANT_ONLY`** – when several jobs don't fit, but do without their optional work: "Only the important parts:
  137 calls".
- **`NOT_NOW`** – always: "Not now: starts again at 00:00 UTC".

Each choice has its `units()` (or several jobs' `parts()`) to run, and whether it's `affordable()`. Asking holds nothing: whatever is picked is
checked again when it runs, so if other work spent the calls meanwhile, the run is refused with its reason.

In a web app, that's two requests: one for the choices, one to run the one picked.

```java
@GetMapping("/api/matches/{id}/follow/estimate")       // the pop-up: why, and the choices
Estimate estimate(@PathVariable long id) {
    return steward.estimate(new LiveMatch().every(Duration.ofSeconds(seconds)).over(Duration.ofHours(2)));
}

@PostMapping("/api/matches/{id}/follow")               // the person chose: run it
Match follow(@PathVariable long id, @RequestParam long count) {
    return steward.run(new LiveMatch().times(count), () -> followMatch(id, count)).result();
}
```

<sub>Example: [Football Scores API](#example)</sub>

#### Run

A plan of [endpoint](#endpoints) calls can make them itself: `endpoints.calls(...)` is work a plan takes, every call listed, the due ones counted.

```java
Plan refresh = steward.plan()
        .add(endpoints.calls(ScoresApi::fixtures))
        .add(endpoints.calls(ScoresApi::squad));

refresh.estimate().text();         // "16 calls · fits · 886 to spare"
refresh.all().estimate().text();   // "47 calls · fits · 855 to spare": from fresh, for a settings page
refresh.breakdown();               // each call, due or "fetched 2 h ago"
refresh.due();                     // the due calls, for code that makes them itself
refresh.run();                     // makes each due call, saved and noted; the after ones last

endpoints.calls(OddsApi::betWindow).forEach("event", followed).times(3);   // a call per game, 3 windows each
```

<sub>Example: [Football Scores API](#example)</sub>

`run()` makes all of them or none, unless every endpoint is `@StepByStep`, which stops where the allowance can't take
the next call and says why.

Steward warns about calls through the group's client that aren't any of its interface's methods, and about a call
made again and again while it's fresh: "ScoresApi.fixtures(PL) called 12 times today while fresh: read it from where
it's saved".

<!-- /tabs -->

For a single cost with no action, `steward.estimate(resource, cost)` takes an allowance's name and a plain cost instead:
`steward.estimate("scores-api", 12).text()` gives "12 calls · 902 remaining".

### Work

What goes into a [plan](#plans): an action you declare, run as a job, or the calls your app lists for one.

#### Actions

Name each kind of work once, and Steward can price it, check it and learn what it really costs. Most work is more than
one call: a batch across several items, or a job that keeps calling for an hour or two. Things your app only notices,
such as a game finishing, are actions too: they cost nothing, but they can make saved data out of date.

A class of its own, usually a record whose fields say what it's about. One that spends calls says which allowance and
what one costs; one that costs nothing needs nothing more.

<!-- code-tabs -->

```java
@Spends("scores-api") @Cost(1)                                           // 1 per competition
public record Fixtures() implements StewardAction {}

@Spends("scores-api") @Cost(1) @AtMost                                     // 1 per page, up to that many
@RunsAt(OPTIONAL)
public record LastSeason() implements StewardAction {}

@Spends("scores-api") @Cost(2) @StepByStep @Held                     // 2 per refresh: /live, /stats
public record LiveMatch() implements StewardAction {}

@Spends("scores-api") @Cost(2)
public record LiveRefresh(long game, String league) implements StewardAction {}

public record GameFinished(String league, long game, List<Long> team) implements StewardAction {}   // costs nothing
```

<sub>Example: [Football Scores API](#example)</sub>

###### Annotations

| Annotation | What it sets | Required | Default |
|---|---|---|---|
| `@Spends("scores-api")` | which allowance it spends: without it, it costs nothing | for one that spends | costs nothing |
| `@Cost(2)` | your estimated cost of one; runs then learn the [actual cost](#actual-cost). Or `@CostEach` on a field, or your own `cost()` | no | 1 |
| `@RunsAt(OPTIONAL)` | the [priority](#priorities) it runs at (`OPTIONAL` by static import from `Priority`) | no | `NORMAL` |
| `@StepByStep` | each call checked; it stops when the next won't fit | no | all-or-nothing |
| `@AtMost` | its units are a most, not an exact count ("up to 40 calls") | no | exact |
| `@Held` | [holds its likely cost](#runs) while it runs, so other work can't take it | no | holds nothing |

<!-- /code-tabs -->

Its name is the class's in kebab case (`live-refresh`), shown in estimates, breakdowns and the
[web API](#web-api). On a class, `@Spends` takes only the allowance: a cost there stops the start ("Fixtures: @Spends
cost is for methods; use @Cost").

- **Once** – an action on its own is work: `plan.add(new Fixtures())`.
- **Units** – `steward.run(new LastSeason().times(6), work)` runs it for 6 units; `times(6, settings)` keeps its
  learnt cost apart for those settings. The web API takes `?units=6` for it too.
- **Repeated** – `new LiveMatch().every(Duration.ofSeconds(120)).over(Duration.ofHours(2))` is 60 refreshes.
- **A cost of its own** – one that depends on its fields: `@CostEach` on a field (`@CostEach List<String> markets`),
  or a `cost()` method (`return commentary ? 3 : 2;`).
- **A calls list** – `Calls.of(LastSeason.class, () -> ...)` lists the calls it would make.
- **What it's likely to cost** – `steward.estimate(new LiveRefresh(42, "PL").times(1, settings)).likely()`, and
  `most()` for the highest lately.

What Steward knows about an action (its allowance, name, cost of one, priority, "up to") is an `ActionInfo`, which it
hands out to read (`job.action()`, `calls.action()`); your app declares actions as classes, never as one of these.

You choose what one is: an item, a page, a refresh. Without step by step, an action is all-or-nothing: refused before
it starts unless its most fits. Either way, say how many times as a [job](#jobs) wherever that work comes up:
[Plans](#plans), [Asking First](#asking-first), [Runs](#runs) (which learn the [actual cost](#actual-cost)),
[Usage Level](#usage-level) and [Calls](#calls). The calls inside are counted either way.

##### Run Or Publish

An action class that spends calls is run: Steward checks it fits, runs your code, and counts its calls. One that costs
nothing is published, when your app notices it. Either way, once it has happened, endpoints that are
[stale on](#when-its-due) it go stale:

```java
steward.run(new LiveRefresh(42, "PL"), () -> scores.live(42));        // checked, run, counted; then it has happened
steward.publish(new GameFinished("PL", 5512, List.of(64L, 65L)));     // free: it happened
```

<sub>Example: [Football Scores API](#example)</sub>

In Spring Boot, publishing it as a Spring event does the same: `publisher.publishEvent(new GameFinished(...))`. A run
that's refused or stops early hasn't happened.

##### What It Sets Off

A plan of an action counts its own cost and the calls it [fetches straight away](#when-its-due), so the estimate is
what it will really spend, and even a free action has one when it sets fetches off:

```java
steward.plan().add(new LiveRefresh(42, "PL")).estimate();                      // 2, and stats(42) fetched now: 3 calls
steward.plan().add(new GameFinished("PL", 5512, List.of(64L))).estimate();    // only what it fetches now: 1 call
```

<sub>Example: [Football Scores API](#example)</sub>

Calls that only go stale add nothing until they're fetched.

##### Jobs

The action is what one costs; the job is how many. Say it the way you know it:

| You know | Write | Such as |
|---|---|---|
| the exact calls | [`Calls`](#calls) | the competitions due for a refresh: Steward counts them |
| just how many | `.times(count)` | 5 pages of last season |
| how often, for how long | `.every(frequency).over(span)` | a live match: nobody knows its calls in advance |


```java
int count = 5;                                                  // how many this time: 5 competitions
new Fixtures().times(count);

int seconds = 120;                                              // refresh every 120 s
new LiveMatch().every(Duration.ofSeconds(seconds)).over(Duration.ofHours(2));   // for 2 hours: 60 refreshes
```

<sub>Example: [Football Scores API](#example)</sub>

- **Once** – an action on its own counts as one: `.add(new Fixtures())`.
- **Repeated work** – `every(...).over(...)` works out the count (rounded down, at least 1), and its
  [actual cost](#actual-cost) is learnt separately for each frequency.
- **A setting that changes how many** – work out the count in your app and pass it to `times(count)`.
- **A setting that changes what one costs** – declare another action, such as one with full detail and one without, and
  pick the one the setting asks for.

#### Calls

An action's calls this time: your app lists the calls its work will make, in order, each due or not, built from its own
data and settings each time it's asked. Steward counts them, so a [plan](#plans) needs no `times(...)`, and answers what
a person sees: the action's priority, the unit, how many are due, their order and what the due ones cost.

```java
Calls squads = Calls.of(SQUADS, () -> teams.playingSoon().stream()
        .map(t -> new Calls.Entry(t.name() + " · squad", "players and their season stats", t.nextGameDay(),
                t.squadIsOld(), t.squadIsOld() ? null : "saved after their last game"))
        .toList());

steward.plan().add(squads).estimate().text();          // the due ones: "up to 2 calls · 902 remaining · fits 451 times"
steward.plan().add(squads).all().estimate().text();    // every one, as if nothing were saved: "up to 3 calls · …"

Calls.Answer a = squads.answer(steward);       // the same as a plan's breakdown() gives for it
a.priority();   // NORMAL
a.due();        // 2 (of a.total(): 3)
a.cost();       // "up to 2 calls"
a.calls();      // Brentford · squad (not due: saved after their last game), 1. Peterborough · squad, 2. Oxford · squad
```

<sub>Example: [Football Scores API](#example)</sub>

- **Due or all** – a plan counts the due calls (what running it now costs); `all()` counts every one listed (what it
  costs from fresh, for a settings page). Jobs from `times` and `every`/`over` count the same either way.
- **In order** – list the calls in the order your work makes them. The due ones are numbered from 1 in that order,
  which is the order What Fits cuts them in.
- **Due or not** – a call that isn't due (what's saved is still current) is listed but not counted; say why with its
  last argument, or leave it null.
- **Nothing spent** – counting and answering make no calls and hold nothing. Build the list from what's saved, never
  by calling the API.

Declared as a Spring bean, its calls are also on the [Actuator Endpoint](#actuator-endpoint) at
`/actuator/steward/{resource}/{action}`.

### Each Call's Values

Where each parameter's values come from: a small class of yours for each, read each time it's needed, so a changed
setting changes the calls. Steward only calls them:

```java
@GetExchange("/teams/{id}/squad")
@ForEach(value = TeamIds.class, after = "fixtures")                  // known once fixtures are saved
@StepByStep                                                           // a plan may make some, in order
Squad squad(@PathVariable long id);

@GetExchange("/results/{league}")
@ForEach(Leagues.class)                                               // one call per ticked league
@Pages(param = "page", atMost = 5, until = LastResultsPage.class)
@RunsAt(OPTIONAL)
Results results(@PathVariable String league, @RequestParam int page);

@GetExchange("/odds/{event}")
@With(param = "markets", value = TickedMarkets.class)                // the same for every call
@With(param = "regions", value = TickedRegions.class)
@Cost(1)                                                              // 1 per market per region
EventOdds odds(@PathVariable String event, @RequestParam @CostEach List<String> markets,
               @RequestParam @CostEach List<String> regions);
```

<sub>Example: [Football Scores API](#example)</sub>

The classes, each a few lines:

```java
record Leagues(Settings settings) implements Values {
    public Collection<?> values() { return settings.leagues(); }               // "PL", "ELC"…
}

record TeamIds(FixtureRepository fixtures, Settings settings) implements Values {
    public Collection<?> values() { return fixtures.teamIds(); }               // empty until fixtures are saved
    public OptionalLong atMost() { return OptionalLong.of(settings.clubCount()); }   // until then: up to every club
}

record TickedMarkets(Settings settings) implements Value {
    public Object value() { return settings.markets(); }
}

record LastResultsPage() implements LastPage<Results, Void> {
    public boolean last(Results page, Void none) { return page.page() >= page.totalPages(); }
}
```

<sub>Example: [Football Scores API](#example)</sub>

- **Values** – a plain value ("PL") fills the one parameter nothing else fills (or the one `@ForEach(param = …)`
  names); a record's fields fill the parameters of the same names, such as `record Game(String sport, String event)`.
- **Not known yet** – with no values yet, `atMost()` is counted, as "up to 92 calls"; a plan makes the `after` call
  first, then lists the real values.
- **Pages** – called until `until` says it was the last, or `atMost`; estimates count `atMost` until a call's page
  count is learnt. Most APIs need no class of their own: `LastPage.WhenEmpty` (the page has no items) or
  `LastPage.WhenShort` with `@Pages(size = 100)` (fewer items than a full page). A class that needs the call's values
  takes the call's values: `LastPage<Results, Args>`, reading `args.text("league")`.
- **Costs** – `@Cost` when you know it before the call, times each `@CostEach` parameter's items; otherwise learnt
  from the API's headers (1 until then). The headers are read after every call either way, and Steward warns when
  they disagree with `@Cost`.

`@Cost` takes your API's rule in one of three forms:

| Form | When | Example |
|---|---|---|
| a number | every call costs the same | `@Cost(2)`, on the method or the whole interface |
| per item | the cost follows what's sent, such as 1 per item in a list | `@Cost(1)` with `@CostEach List<String> markets` |
| learnt | you can't say before the call | no `@Cost`: learnt from the API's headers |

Where a setting adds several items (a checkbox that sends three markets), put them all in the list. Where one item
costs more than the rest, count it in the list it gives, or leave the cost to be learnt.

In Spring Boot, each class is your bean of that type, else one Steward builds with its dependencies. Without Spring
Boot, give `StewardEndpoints` the ones that need anything; one with a no-argument constructor is made for you:

```java
StewardEndpoints endpoints = new StewardEndpoints(steward, new Leagues(settings), new TeamIds(fixtureRepository, settings));
```

<sub>Example: [Football Scores API](#example)</sub>

### Actual Cost

The actual cost of work, learnt from its runs, in place of your estimated cost, for work that can't be costed in advance: how many calls it makes depends on what happens while it runs. In the
example, a live match is 2 calls a refresh (`/live` and `/stats`), plus one for each event (`/events/{n}`), and nobody
knows how many there will be.

```java
steward.plan().add(new LiveMatch().every(Duration.ofSeconds(120)).over(Duration.ofHours(2)))
        .estimate().cost();   // 132: the average of recent runs
```

<sub>Example: [Football Scores API](#example)</sub>

Steward learns from the runs it has seen at the same frequency; you only read the result:

| | Actual cost | Estimate for the next run |
|---|---|---|
| Before any run | | **120**: your estimated cost, 2 × 60 refreshes |
| Run 1 (9 events) | 129 | 120: fewer than 3 runs, still your estimate |
| Run 2 (21) | 141 | 120 |
| Run 3 (6) | 126 | **about 132**: the average of 129, 141 and 126 |
| Run 11 on | | the average of the last 10 runs |

- **A new frequency** – refresh every 60 s instead, and it starts again from your estimated cost.
- **An estimate, never a promise** – a busy run costs more than the average, a quiet one less. The calls *remaining* are
  exact; what work *will* cost is not. That's why the lines say "about", and why the reserve exists.
- **Only estimates change** – never a limit, the reserve or your settings.
- **Known costs need no learning** – 5 items = 5 calls: give it its exact count.

#### Runs

Run work through Steward, so every call inside counts towards it and its actual cost is learnt.

```java
Job match = new LiveMatch().every(Duration.ofSeconds(120)).over(Duration.ofHours(2));   // a 2-hour match, 60 refreshes
Steward.Ran<Match> ran = steward.run(match, () -> followMatch(id));
ran.spent();     // 129
ran.stopped();   // null, or "Stopped: 1 call needed, 0 remaining (50 kept spare) until it resets"
```

<sub>Example: [Football Scores API](#example)</sub>

- **All-or-nothing** – refused before it starts unless its most fits.
- **Step-by-step** – stops part way when the next call won't fit, and `stopped()` says why.

Only runs that finish are learnt from.

Work that mustn't stop half way can hold its likely cost while it runs, so other work can't take it:

```java
@Spends("scores-api") @Cost(2) @StepByStep @Held
public record LiveMatch() implements StewardAction {}

steward.run(match, () -> followMatch(id));   // holds about 132 calls; what's unspent is released at the end
```

<sub>Example: [Football Scores API](#example)</sub>

### Fetch

With the API's calls [described as an interface](#define-endpoints), Steward knows every call your app can make: which are due,
what they'll cost and whether they fit, so estimates need no counts or costs from you, and "fetched" and "saved" stay
in step, wherever you keep the data. Your code calls `scoresApi.fixtures("PL")` as usual; the `StewardEndpoints` bean reads,
and plans take its calls. Here's the [example](#example)'s whole interface, with Steward's annotations: what's true of
each endpoint ([APIs](#define-endpoints)), and which calls your app makes and where their responses go (this
section):

<!-- code-tabs -->

```java
@HttpExchange
public interface ScoresApi {

    @GetExchange("/fixtures/{league}")
    @ForEach(Leagues.class)                                               // one call per ticked league
    @Stale(after = "6h")                                                     // due again once it's 6 hours old
    @SaveWith(FixtureSaver.class)                                         // where the response goes
    List<Fixture> fixtures(@PathVariable String league);

    @GetExchange("/results/{league}")
    @ForEach(Leagues.class)
    @Pages(param = "page", atMost = 5, until = LastResultsPage.class)
    @RunsAt(OPTIONAL)                                        // only while plenty is left
    @Stale(after = "forever")                                                // last season never changes
    @SaveWith(ResultSaver.class)
    Results results(@PathVariable String league, @RequestParam int page);

    @GetExchange("/teams/{id}/squad")
    @ForEach(value = TeamIds.class, after = "fixtures")                  // known once fixtures are saved
    @StepByStep                                                           // a plan may make some, in order
    @Stale(after = "1d")
    @SaveWith(SquadSaver.class)
    Squad squad(@PathVariable long id);

    @GetExchange("/odds/{event}")
    @ForEach(value = UpcomingEvents.class, after = "fixtures")
    @With(param = "markets", value = TickedMarkets.class)                // the same for every call
    @With(param = "regions", value = TickedRegions.class)
    @Cost(1)                                                              // 1 per market per region
    @Stale(after = "10m")
    @SaveWith(OddsSaver.class)
    EventOdds odds(@PathVariable String event, @RequestParam @CostEach List<String> markets,
                   @RequestParam @CostEach List<String> regions);

    // A live match: called directly while it's followed, as an action (Usage → Actions)
    @GetExchange("/matches/{id}/live")
    Live live(@PathVariable long id);

    @GetExchange("/matches/{id}/stats")
    Stats stats(@PathVariable long id);

    @GetExchange("/matches/{id}/events/{n}")
    MatchEvent event(@PathVariable long id, @PathVariable int n);
}
```

<sub>Example: [Football Scores API](#example)</sub>

##### Annotations

| Annotation | What it sets | Required | Default |
|---|---|---|---|
| `@ForEach(param, values, atMost, after)` | one call per value (no `param`: each value's fields fill the parameters of the same names); `atMost` while not known yet; the call that makes them known | no | one call |
| `@SaveWith(value, has)` | where the response goes; whether it's still there | no | not saved |
| `@StepByStep` | a plan may make some of its calls, in order | no | all or none |
| `@With(param, value)` | a parameter the same for every call | no | none |

The rest are explained with [Endpoints](#endpoints).

<!-- /code-tabs -->

These are Steward's annotations, added to the methods of Spring's interface, as `@Cacheable` or `@Transactional` are
added to a method: Spring reads its own (the path, the parameters) and Steward reads its own. Without them, the
interface is a plain Spring client whose calls are still checked and counted.

```java
endpoints.call(ScoresApi::fixtures, "PL").read(() -> fixtures.findByLeague("PL"));   // fetches first only if due
steward.plan().add(endpoints.calls(ScoresApi::fixtures)).estimate();           // "2 calls · 902 remaining · fits 451 times"
```

<sub>Example: [Football Scores API](#example)</sub>

Any endpoint can also be named by writing its call on a stand-in, which only records which one it is: the only way
for one with more than three parameters. A value you write is the same for every call it lists; null (or 0, false)
leaves that parameter to `@ForEach`, `@With` or `forEach`:

```java
endpoints.calls(ScoresApi.class, api -> api.odds(null, null, null));                  // any number of parameters
endpoints.call(ScoresApi.class, api -> api.odds("ev-1", markets, regions)).read(() -> saved.odds("ev-1"));
```

<sub>Example: [Football Scores API](#example)</sub>

To list calls your app works out itself, give them as records whose fields fill the parameters of the same names,
and name the list after one of your [action classes](#actions), so it reads and prices as that action (each call
still at its own cost):

```java
record Upcoming(String event) { }

Calls bettingWindow = endpoints.calls(ScoresApi.class, api -> api.odds(null, List.of("h2h", "totals"), List.of("uk")))
        .forEach(List.of(new Upcoming("ev-1"), new Upcoming("ev-2")))
        .as(BetWindow.class);                       // "bet-window", its priority; 2 calls of 2 credits
```

<sub>Example: [Football Scores API](#example)</sub>

A call's label shows only what differs between its calls ("ev-1", "ev-2"), in your words with `CallNames`.

Each call in a calls answer carries its own cost (an endpoint's, from `@Cost` and `@CostEach`), and the answer's total
adds the due ones up: a list of 12 calls at 2 credits reads "24 credits". A plain `Calls.Entry` costs the action's cost
per unit, unless you give it its own (its last argument).

### When It's Due

A call is due when it's never been fetched, when its data has gone stale, or when its `has` check says the data is gone.
When it goes stale is on the endpoint, with `@Stale(after)`: a duration (`6h`, `30m`, `1d`) or
`forever`. With none, every call is due.

```java
@GetExchange("/fixtures/{league}")
@Stale(after = "6h")                                    // fetched within 6 hours: not due
List<Fixture> fixtures(@PathVariable String league);

@GetExchange("/results/{league}")
@Stale(after = "forever")                               // last season never changes
Results results(@PathVariable String league, @RequestParam int page);
```

<sub>Example: [Football Scores API](#example)</sub>

To change it without a rebuild (busier on match days, say), an allowance's `fetch` rule overrides it, by path:

```yaml
steward:
  allowances:
    scores-api:
      fetch:
        - path: /fixtures/**
          stale-after: 30m
```

<sub>Example: [Football Scores API](#example)</sub>

Staleness that needs logic, such as "a past season never changes", is a `StalenessPolicy` bean, asked before both.

Data that goes stale when something happens, rather than with age, is `@Stale(on)` an [action](#actions): its calls go
stale once that action has happened (published, or run to the end):

```java
@GetExchange("/results/{league}")
@Stale(on = GameFinished.class)                         // due again once a game in that league finishes
Results results(@PathVariable String league, @RequestParam int page);

@GetExchange("/teams/{team}/squad")
@Stale(on = GameFinished.class)                         // due again for both teams
Squad squad(@PathVariable long team);

@GetExchange("/matches/{game}/stats")
@Stale(on = LiveRefresh.class, now = true)      // fetched straight away after each live refresh
Stats stats(@PathVariable long game);
```

<sub>Example: [Football Scores API](#example)</sub>

- **Matched by name** – an action's fields match the endpoint's parameters with the same names, so
  `GameFinished("PL", 5512, [64, 65])` makes `results("PL")`, `squad(64)` and `squad(65)` due, and nothing else. A
  field holding several values matches each; an action with no fields matches every call.
- **Due until fetched** – it's kept in the fetch log, so it lasts over a restart.
- **`now = true`** – fetched as soon as the action happens, at the endpoint's priority and within the allowance; what
  doesn't fit stays due, with a warning. Without it, nothing is spent until the data is next needed.
- **With `@Stale(after)`** – due when either says so.

### Keeping The Data

Steward never keeps or maps your data: `@SaveWith` hands each response to your own code (here
`@fixtureRepository`, your app's repository), then notes the fetch, in one
short transaction after the call. A save that fails notes nothing, so the call stays due. Keep it however suits you:

<!-- tabs: on the docs site, these are tabs -->

#### Table Rows

Spring Data JDBC maps it to your table, so you can query it:

```java
@Table("fixture")
public record Fixture(@Id long id, String league, String home, String away, Instant kickoff) { }

public interface FixtureRepository extends ListCrudRepository<Fixture, Long> {
    List<Fixture> findByLeague(String league);
}

@SaveWith(FixtureSaver.class)

record FixtureSaver(FixtureRepository fixtures) implements Saver<List<Fixture>, Void> {
    public void save(List<Fixture> response, Void none) { fixtures.saveAll(response); }
}
```

<sub>Example: [Football Scores API](#example)</sub>

#### In-Memory Cache

Spring's cache (Caffeine, say), with `has` so a restart that empties it makes the calls due again:

```java
@SaveWith(CachedFixtures.class)

record CachedFixtures(FixtureCache cache) implements Saver<List<Fixture>, Args> {      // Args: the call's values by name
    public void save(List<Fixture> response, Args args) { cache.put(args.text("league"), response); }
    public boolean has(Args args) { return cache.has(args.text("league")); }
}
```

<sub>Example: [Football Scores API](#example)</sub>

#### Anything Else

A file, Redis, another service: any class that takes the response. With your own class for the interface (an SDK, the
Java HttpClient), you can save in it instead, with the fetch:

```java
public List<Fixture> fixtures(String league) {
    List<Fixture> fixtures = sdk.fixtures(league);
    StewardEndpoints.save(() -> fixtureFiles.write(league, fixtures));   // saved and noted together once this returns
    return fixtures;
}
```

<sub>Example: [Football Scores API](#example)</sub>

<!-- /tabs -->

Steward's note of what was fetched and your data should last as long as each other: data in tables with
`steward.store: database`, data in memory with `steward.store: memory`, or a `has` check.

#### Endpoints Or Spring's Cache?

Spring's `@Cacheable` also reuses a copy until it expires, and with Steward counting its misses it's enough when you
only need "don't call this again for a while", an in-memory copy is fine, and the allowance is roomy. Endpoints add
what a cache can't know:

- **What's coming** – a cache only knows what it was asked for, and can't say how old it is. Steward knows every call
  your app will make (`@ForEach`) and when each was fetched, so a plan can say what tomorrow costs before it runs.
- **The allowance** – a cache refetches when an entry expires, however little is left. Steward checks first, and with
  only the reserve left it uses what's saved (`stale-if-low`).
- **Your own tables** – a cache holds each response as it came; with endpoints the data goes where you can query it,
  and survives a restart.

### Reading

`endpoints.call(...).read(...)` fetches first only when the call is due and affordable, then runs your reader:

```java
List<Fixture> pl = endpoints.call(ScoresApi::fixtures, "PL").read(() -> fixtures.findByLeague("PL"));

StewardEndpoints.Read<List<Fixture>> r = endpoints.call(ScoresApi::fixtures, "PL").readWithInfo(() -> fixtures.findByLeague("PL"));
r.age();       // 2h: "updated 2 hours ago"
r.fetched();   // whether it called the API just now
r.stale();     // older than its @Stale(after), because the allowance was low
```

<sub>Example: [Football Scores API](#example)</sub>

| To | Write |
|---|---|
| fetch it only if it's due, with no reader | `endpoints.call(ScoresApi::squad, 64).fetchIfDue()` (true if it fetched) |
| ask whether it's due, and why | `endpoints.call(ScoresApi::squad, 65).due()` ("due: never fetched") |
| note a fetch your app made before Steward | `endpoints.call(ScoresApi::fixtures, "PL").fetchedBefore(at)` (only if Steward has none) |
| fetch whatever its age (a Refresh button) | `StewardEndpoints.refetch(() -> …)` |
| never fetch (offline, or saving calls) | `StewardEndpoints.savedOnly(() -> …)` |
| make it due now (you know it changed) | `endpoints.call(ScoresApi::fixtures, "PL").evict()` |
| stale sooner this time (match day) | `endpoints.call(ScoresApi::fixtures, "PL").read(Duration.ofMinutes(10), reader)` |

When only the reserve is left, a due read uses what's saved, up to `stale-if-low` old, rather than refusing.

### Searches

Each call is tracked with its arguments, so a search for something new is always fetched, and the same search again
within its `@Stale(after)` is read from what's saved. But a search can't be planned (nobody knows what people will type),
and with a limited API each one costs a call. Two ways to offer a search:

- **Keep your own copy and search it** (best when you can): fetch the lists you need, only what's stale and planned to
  fit, then search your own tables. Searching then costs nothing, however many people use it.
- **Call the API's search** when a copy doesn't work: the data is too large to copy (every product in a shop, every
  address in a country), it changes too fast to be worth keeping (live prices), the API's terms don't let you store
  it, or searches are rare enough that a copy would cost more calls than it saves. Each search is then checked and
  counted, like a [single call](#vendor-sdk); give it a `@Stale(after)` only if the same searches come up again.

### Web API

What your pages need to show an allowance: each API's balance, how heavy a run is, whether to ask before work that
costs, and the calls an action would make. It only reads and plans: nothing here calls the API, spends or holds
anything.

<!-- tabs: on the docs site, these are tabs -->

#### In Spring Boot

A Spring Boot web app (Spring MVC) gets it with nothing to write. It's served under `/allowances`:

| Request | Answers |
|---|---|
| `GET /allowances` | Every allowance's [balance](#balance) |
| `GET /allowances/{resource}` | One allowance's balance |
| `GET /allowances/{resource}/level?each=&low=&medium=` | How heavy a run costing `each` is: None, Low, Medium or High, how many a period covers and how many more fit now (`left`) |
| `GET /allowances/actions/{action}/estimate?units=&settings=` | Whether to ask before one action runs, and the choices |
| `GET /allowances/actions/{class}/estimate?{fields}` | The same for an [action class](#actions), such as `live-refresh?game=42&league=PL`, with what it sets off |
| `GET /allowances/actions/{action}/estimate?calls=due` | The same, priced from the action's own [calls list](#calls): the due calls, each at its own cost (`calls=all`: every call, as from fresh) |
| `POST /allowances/estimate` | The same for several actions as one [plan](#plans), from `[{action, units}]`; a part with no units (`{action}`, or `{action, calls: "all"}`) is priced from its calls list |
| `GET /allowances/actions/{action}/calls` | The calls an action would make, from its [`Calls`](#calls) bean |
| `GET /allowances/actions/{action}/price?units=&{fields}` | What an action costs, worded ("2 credits"): an [action class](#actions) from its fields, such as `extra-markets?markets=btts,totals`; no calls |

Actions are found by name: action classes in your app's packages by their kebab-case name, and your `Calls` beans, so each needs its own name; two with one name stop the start. A missing field is a 400 naming it. An unknown action or API answers 400, and an action with no `Calls` bean 404, as a Problem Detail.

An estimate for 12 squads with 900 remaining and 50 kept spare (shortened here: it has every field the Java `Estimate` has):

```json
{
  "affordable": true,
  "cost": 12,
  "text": "up to 12 calls · 850 remaining · fits 70 times",
  "ask": false,
  "why": null,
  "choices": [
    { "kind": "ALL", "units": 12, "cost": 12, "affordable": true, "text": "up to 12 calls · 850 remaining", "parts": [] }
  ],
  "usage": { "resource": "scores-api", "limit": 1000, "remaining": 900, "reserve": 50 }
}
```

<sub>Example: [Football Scores API](#example)</sub>

To serve it somewhere else, or not at all:

<!-- code-tabs -->

```yaml
steward:
  web:
    base-path: /api/allowances  # served here instead of /allowances
```

<sub>Example: [Football Scores API](#example)</sub>

##### Options

| Option | What it does | Default |
|---|---|---|
| `steward.web.base-path` | Where the web API is served | `/allowances` |
| `steward.web.enabled` | `false`: no web API at all | `true` |

<!-- /code-tabs -->

The answers are Steward's own JSON. If your API wraps its answers in a format of its own, turn the web API off and
answer from `StewardActions` in your own controller, as the Without Spring Boot tab shows. The endpoints have no security of their own:
your app's security covers them like any other URL.

#### Without Spring Boot

Every answer comes from `StewardActions`, which is plain Java. Make one from your calls lists and action classes, and serve
its answers with whatever web server your app uses:

<!-- code-tabs -->

```java
StewardActions actions = StewardActions.of(steward, List.of(squadsCalls), List.of(Fixtures.class, Squads.class));
Estimate e = actions.estimate(Ask.of("squads").units(75));   // affordable? ask first? e.ask(), e.why(), e.choices()
```

<sub>Example: [Football Scores API](#example)</sub>

##### Methods

| Method | Answers |
|---|---|
| `estimate(action, units, settings)` | The estimate for one action; `settings` is what its learnt cost depends on, or `null` |
| `estimate(parts)` | The same for several actions as one plan, all on one API |
| `calls(action)` | The calls the action would make |
| `action(name)` | The declared action |

<!-- /code-tabs -->

<!-- /tabs -->

## Troubleshooting

When something looks wrong, Steward tells you in one of three ways:

- **A warning** – something doesn't add up, such as its count and the API's, but calls go on. Read the warnings
  below, and fix the cause.
- **An error** – a mistake in how it's set up. The app doesn't start, and the start-up failure names what's wrong:
  there's nothing to catch, only the setup to fix.
- **A refused call** – the allowance can't take it. Your code gets a `Steward.Refused` where it made the call, which
  you can [handle](#when-a-call-is-refused) in a web request or a scheduled job.

### Reading Warnings

```java
List<Steward.Warning> warnings = steward.balance("scores-api").warnings();   // empty when all is well
warnings.forEach(w -> log.warn("scores-api: {}", w.text()));
```

<sub>Example: [Football Scores API](#example)</sub>

They're also on the [Actuator Endpoint](#actuator-endpoint) (`/actuator/steward`), and counted by the `steward.warnings`
[meter](#metrics), for an alert.

### Warnings

A warning that starts "Possibly" is a guess from a pattern Steward has seen a few times; the others are what the
API said.

| Warning | Usually means | What to do |
|---|---|---|
| The API says its limit is 500; declared 1000. | The declared limit is wrong | Fix `limit()` |
| Possibly calls cost about 2 calls each lately, not 1 as estimated. | The estimated cost is wrong | Fix the cost in the client or action |
| Possibly something else is using this key: … | Another program shares the key | Give each program its own key |
| No usage headers read in the last 20 responses: … | The allowance's `headers()` names the wrong ones | Check the API's docs, fix `headers()` |
| Possibly these headers are a rate limit's, not the allowance: … | They're per-minute headers | Name the day's or month's headers |
| Not checked since the restart: … | Kept in memory, waiting for the API's count | Nothing: it clears on the next response |
| The API's count fell 100 more than our 1 call since its last response: … | Another app used some of the allowance | Give each program its own key |
| The API refused a call as its allowance is used up: nothing is sent until … | The [API said no](#when-the-api-refuses-a-call) | Nothing: it clears at that time |
| Couldn't read the API's count: its usage check failed, … | The usage endpoint is down or `usage()` is wrong | Check `usage()`; Steward counts on meanwhile |
| At this rate it runs out around 24 Dec, 7 days before it resets. | Spending faster than the allowance lasts (once a tenth of the period has gone) | Spend less, or a bigger plan |
| Possibly "ScoresApi.odds" costs about 8 credits, not 4 as its @Cost says. | An [endpoint](#endpoints)'s `@Cost` is wrong | Fix the expression |
| 3 calls through scores-api's client today weren't any ScoresApi method | Code calls the API around the interface | Call it through the interface |
| ScoresApi.fixtures(PL) called 12 times today while fresh: read it from where it's saved | Code calls the API where it should [read](#reading) | `endpoints.call(...).read(...)`, or your own store |
| Ran out on 4 of the last 7 days (around 18:10): about 1,400 calls a day would cover what was asked for. | The allowance keeps running out (3 or more of the last 7 periods) | A plan of about that size, or less work; it counts what was refused, so it may be a little low |

### Errors

A mistake in how Steward is set up stops the app as it starts, naming what's wrong, so it's never found later:

| Mistake | Message |
|---|---|
| Two allowances with one name | Two allowances are named scores-api |
| An allowance with no limit or period | `steward.allowances.scores-api` needs a limit and a period (day or month) |
| A `@Stale(after)` that isn't a duration | ScoresApi.fixtures: @Stale(after) is a duration (6h, 30m, 1d) or forever, not often |
| A `stale-after` that isn't a duration | `steward.allowances.scores-api.fetch /fixtures/**`: stale-after is a duration (6h, 30m, 1d) or forever, not often |
| A rule class Steward can't make | ScoresApi.fixtures: names Leagues, which isn't registered with endpoints.use(...) and has no no-argument constructor |
| A `@ForEach` whose `after` names no method | ScoresApi.squad: @ForEach after names no method of ScoresApi: fixturs |
| Two endpoint methods with one name and number of parameters | ScoresApi.odds: two methods with 2 parameters; Steward needs each endpoint to be one method (rename one) |
| A `@Stale(on)` action whose fields match none of the endpoint's parameters | ScoresApi.fixtures: OrderShipped has no field named like its parameters (league) |

Asking about an allowance that isn't declared, such as `steward.balance("scores-ap")`, throws an
`IllegalArgumentException`: "No allowance declared for scores-ap".

## Monitoring

To watch the allowances from outside the app: on a dashboard, with alerts, or from an admin tool.

### Metrics

Each allowance becomes Micrometer meters tagged with its `resource`, ready for a dashboard and alerts. Spring Boot
sets them up; without it, bind them yourself: `new StewardMetrics(steward).bindTo(registry)`.

- **`steward.remaining`, `steward.spent`, `steward.limit`** – this period.
- **`steward.available`** (tag `priority`) – what work at each priority may still spend.
- **`steward.refused`** – calls refused: too little remaining, or too fast.
- **`steward.warnings`** – how many warnings there are now.

### Actuator Endpoint

In an app with Spring Boot Actuator, `/actuator/steward` shows every allowance now, `/actuator/steward/{resource}`
one, and `/actuator/steward/{resource}/{action}` the calls of an action your app declared a [`Calls`](#calls) bean for
(404 when there's none). It's read-only, and like any Actuator endpoint it's only served once you expose it:

```yaml
management:
  endpoints:
    web:
      exposure:
        include: steward
```

## Testing

So your app's tests never call a real API, keep the count in memory and turn the start-up check off.

<!-- tabs: on the docs site, these are tabs -->

#### In application.yaml

```yaml
steward:
  store: memory
  catch-up-on-start: false
```

#### By Hand

`Steward.forTests` keeps the count in memory and takes the API's count as heard, so optional work runs as it would in
a running app (a new Steward in memory waits for the API's count first). With a fixed clock, too:

```java
Steward steward = Steward.forTests(Clock.fixed(tenAm, ZoneOffset.UTC), new ScoresAllowance());
steward.hooks().said("scores-api", 52L, 1000L, null);   // as if the API said 52 remaining
```

<sub>Example: [Football Scores API](#example)</sub>

<!-- /tabs -->

### Testing Endpoints

Bind Spring's `MockRestServiceServer` to the group's client, so the interface's calls get your canned responses, and
the saver, the note of what was fetched and plans all run as they would:

```java
static MockRestServiceServer server;

@Bean
RestClientHttpServiceGroupConfigurer testServer() {
    return groups -> groups.filterByName("scores-api").forEachClient((group, builder) ->
            server = MockRestServiceServer.bindTo(builder).build());
}

@Test
void refreshSavesWhatsDue() {
    server.expect(requestTo("https://api.football-scores.example/fixtures/PL"))
          .andRespond(withSuccess("[{\"id\": 1, \"home\": \"Arsenal\"}]", MediaType.APPLICATION_JSON));
    steward.plan().add(endpoints.calls(ScoresApi::fixtures)).run();
    assertThat(fixtures.findByLeague("PL")).hasSize(1);
}
```

<sub>Example: [Football Scores API](#example)</sub>

To test code that reads without any calls, run it inside `StewardEndpoints.savedOnly(() -> …)`.

## Glossary

The words these docs use, each with where it's explained.

| Word | Means |
|---|---|
| **Action** | A kind of work your app does, as a class (`StewardAction`): what it costs, its priority, whether it can stop part way. See [Actions](#actions). |
| **Affordable** | Whether work fits what's remaining at its priority now. Part of an [estimate](#estimate). |
| **Allowance** | How much of one API you may use, over what period (1,000 calls a day), and how Steward learns what's left. Its name (`scores-api`) is how everything else refers to it. See [Allowances](#allowances). |
| **Balance** | What's spent and remaining of an allowance, kept in step with the API's own count. See [Balance](#balance). |
| **Calls** | The list of calls behind a piece of work this time, each due or not, in order. See [Calls](#calls). |
| **Cost** | What one call or one run spends, from `@Cost`, the API's headers or what Steward has learnt. See [Actual Cost](#actual-cost). |
| **Due** | A call whose data needs fetching: never fetched, stale, or missing where it's kept. See [When It's Due](#when-its-due). |
| **Endpoint** | One of the API's calls, described as a method of an interface, so Steward knows when it's due and what it costs. See [Endpoints](#endpoints). |
| **Estimate** | Steward's one answer to "can I afford this?": the cost, whether it's affordable, how many times it fits, and what to ask the person. See [Estimate](#estimate). |
| **Fetch log** | Steward's record of when each call was last fetched (never the data itself), kept with its count. See [Fetch](#fetch). |
| **Held** | A running piece of work keeping its likely cost aside, so other work can't spend it. See [Runs](#runs). |
| **Job** | An action with how many times it runs (`.times(n)`, `.every(...).over(...)`). See [Jobs](#jobs). |
| **Level** | None, Low, Medium or High: how many runs of a piece of work the allowance covers. See [Usage Level](#usage-level). |
| **Plan** | Work you're about to do, added piece by piece and read before it runs. See [Plans](#plans). |
| **Pooled** | One key shared by many people, each person's share counted and, optionally, capped. The other mode is **individual**. See [Modes](#modes). |
| **Priority** | Essential, normal or optional: which work stops first when the limit runs low. See [Priorities](#priorities). |
| **Refused** | A call or piece of work Steward stopped before it was sent, because it wouldn't fit; it's never counted. See [When A Call Is Refused](#when-a-call-is-refused). |
| **Reserve** | The calls kept spare for essential work: normal work stops there, optional work earlier. See [Priorities](#priorities). |
| **Saver** | Your class that keeps an endpoint's response (`@SaveWith`), and can say whether the data is still there. See [Keeping The Data](#keeping-the-data). |
| **Spare capacity** | Calls that would go unused before the allowance resets, which background work may take. See [Spare Capacity](#spare-capacity). |
| **Stale** | Saved data old enough to fetch again (`@Stale(after)`), or made out of date by an action (`@Stale(on)`). See [When It's Due](#when-its-due). |
| **Usage check** | An API's own "how much is left" endpoint, which Steward asks to put its count right. See [Usage Check](#usage-check). |
| **Usage headers** | The response headers in which an API says what's remaining. See [Usage Headers](#usage-headers). |

## Limitations

Where Steward falls short, and what to do about it:

- **Reactive and streaming calls** – `steward.spend` counts when a call returns, so a reactive `WebClient` (whose
  `Mono` returns before anything is sent) needs `.block()` inside it. There's no reactive interceptor yet.
- **Searches** – each different search adds a row to `steward_fetch` (the call and when, never the results), and those
  rows aren't cleared yet. Prefer searching your own copy where you can: see [Searches](#searches).
- **Used up, then upgraded** – if the free allowance runs out and you then buy a bigger plan, Steward has 0 remaining and
  sends nothing, so no response comes back with the new numbers. It catches up when the period resets, or sooner if the
  API has a usage check (asked again once its number is 15 minutes old).
- **An API that never says its limit** – in its headers or a usage check. Then the limit you declare is all Steward
  knows. Don't hard-code it: put it in `application.yaml` (`steward.allowances.<name>.limit`) or let your app's
  settings change it, so a user who upgrades can say so.
- **Several apps on one key** – each keeps its own count. With usage headers they stay close to the API's count,
  since every response brings it; without them, each only counts its own calls. Priorities apply within one app, not
  across them. Give each app its own key where the API allows.
- **Endpoints need Spring's `RestClient`** – an HTTP service group whose client is `WebClient` isn't counted, and
  each endpoint must be one method (two with the same name and number of parameters stop the start).
- **Repeated work isn't an endpoint yet** – a live match's refreshes still go through an [action](#actions)
  (`every(…).over(…)`), and several endpoints can't yet be one unit of work.
- **Spring Boot gets the most** – in other Java apps, [without Spring](#as-a-plain-java-class), allowances are declared in code, a client other than Java's
  `HttpClient` is defined call by call (`steward.spend`), and there's no Actuator endpoint.

Some things Steward [deliberately doesn't do](#what-it-isnt).

## Example Projects

Real projects that use Steward:

- **[Sports Betting Assistant](https://github.com/Freid001/sports-betting-assistant)** – two free tiers (500 credits a
  month, 1,000 calls a day): bet-window odds first, live matches' costs learnt.

Using Steward? Open a pull request to add your project.

---

Rules: `CLAUDE.md`. What it must do: `openspec/specs/`. MIT licence.
