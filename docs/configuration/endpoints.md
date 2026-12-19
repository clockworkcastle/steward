# Endpoints

Define each endpoint of the API you're using. Every call your app makes to it goes through Steward, which [stops](../usage/spend/when-a-call-is-refused.md) any call
that would go over your [allowance](allowances.md) and saves the last of it for [important](../usage/spend/priorities.md) calls. You can
then [estimate](../usage/plan/plans.md#estimate) how many calls a task will use, see its [breakdown](../usage/plan/plans.md#breakdown), [ask first](../usage/plan/plans.md#asking-first)
with the user before spending, and [run](../usage/plan/plans.md) only the calls whose data is stale and needs fetching again.

Define them in one of three ways:

- **Spring HTTP interface** (recommended) – needs the least code.
- **Java HttpClient** – for apps without Spring.
- **Vendor SDK** – the API's own Java library.

Steward has nothing to do with authentication: add the API's key or token as you would without Steward, in an
interceptor, your class or the SDK. Don't make it an argument of the interface's methods; Steward never stores one,
and skips a parameter named `key`, `apiKey`, `api_key`, `token` or `access_token` if you do.

<!-- tabs: on the docs site, these are tabs -->

## HTTP Interface

### Define Endpoints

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

<sub>Example: [Football Scores API](../../README.md#example)</sub>

### Annotations

| Annotation | From | What it says | Default |
|---|---|---|---|
| `@Cost(1)` | Steward | what one call costs, before it's sent; on the interface, every method without its own ([any rule](../usage/plan/each-calls-values.md)) | learnt from the API's headers; 1 until then |
| `@CostEach` | Steward | on a parameter: the cost multiplies by its items (a list's size, a comma-separated text's parts, a number) | – |
| `@DeleteExchange`, `@PatchExchange`, `@PostExchange`, `@PutExchange` | Spring | the same as `@GetExchange`, for DELETE, PATCH, POST and PUT | – |
| `@GetExchange("/fixtures/{league}")` | Spring | send a GET request to this path | – |
| `@HttpExchange` | Spring | on the interface: it's an HTTP client; with a path, the start every method's path shares | – |
| `@RunsAt(OPTIONAL)` | Steward | the [priority](../usage/spend/priorities.md) its calls run at (`OPTIONAL` by static import from `Priority`) | `NORMAL` |
| `@Pages(param = "page", atMost = 5, until = LastResultsPage.class)` | Steward | it comes a page at a time, until your class says the response was the last; `expect = SeasonSaved.class`: how many pages your class expects a call to take (empty: not known), counted before what Steward has learnt or `atMost` | one page |
| `@PathVariable` | Spring | this parameter fills `{league}` in the path | – |
| `@RequestBody` | Spring | this parameter is sent as the request's body | – |
| `@RequestHeader("X-Season")` | Spring | this parameter is sent as a header | – |
| `@RequestParam` | Spring | this parameter is sent in the query: `?page=2` | – |
| `@Stale(after = "6h")` | Steward | how long after it's fetched its data goes stale and it's due again: a duration or `forever` | always due |
| `@Stale(on = GameFinished.class)` | Steward | the [actions](../usage/plan/work.md#actions) it goes stale on; `now = true`: fetched straight away | never by an action |
| `@Describe(what, why, group)` | Steward | how its calls read in [lists of calls](../usage/plan/plans.md#breakdown) | its name and values |

<!-- /code-tabs -->

### Register It

<!-- tabs: on the docs site, these are tabs -->

#### In Spring Boot

Put the interface in an HTTP service group with the same name as its [allowance](allowances.md):

```java
@Configuration(proxyBeanMethods = false)
@ImportHttpServices(group = "scores-api", types = ScoresApi.class)
class ApiConfig { }
```

<sub>Example: [Football Scores API](../../README.md#example)</sub>

Give the group the API's address in `application.yaml`:

```yaml
spring:
  http:
    serviceclient:
      scores-api:
        base-url: https://api.football-scores.example
```

<sub>Example: [Football Scores API](../../README.md#example)</sub>

Then use the `ScoresApi` bean wherever you need it.

#### Without Spring Boot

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

<sub>Example: [Football Scores API](../../README.md#example)</sub>

Your app needs Spring's `spring-web` library (for the HTTP interface), but not Spring Boot.

`AllowanceInterceptor` takes the `Steward`, the allowance's name, and what a call costs until the API's headers say. An
endpoint's own `@Cost` comes first.

<!-- /tabs -->

### Call It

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

<sub>Example: [Football Scores API](../../README.md#example)</sub>

## Java HttpClient

### Define Endpoints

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

<sub>Example: [Football Scores API](../../README.md#example)</sub>

### Annotations

| Annotation | What it says | Default |
|---|---|---|
| `@Cost(1)` | what one call costs, before it's sent; on the interface, every method without its own ([any rule](../usage/plan/each-calls-values.md)) | learnt from the API's headers; 1 until then |
| `@CostEach` | on a parameter: the cost multiplies by its items (a list's size, a comma-separated text's parts, a number) | – |
| `@RunsAt(OPTIONAL)` | the [priority](../usage/spend/priorities.md) its calls run at (`OPTIONAL` by static import from `Priority`) | `NORMAL` |
| `@Pages(param = "page", atMost = 5, until = LastResultsPage.class)` | it comes a page at a time, until your class says the response was the last; `expect = SeasonSaved.class`: how many pages your class expects a call to take (empty: not known), counted before what Steward has learnt or `atMost` | one page |
| `@Stale(after = "6h")` | how long after it's fetched its data goes stale and it's due again: a duration or `forever` | always due |
| `@Stale(on = GameFinished.class)` | the [actions](../usage/plan/work.md#actions) it goes stale on; `now = true`: fetched straight away | never by an action |
| `@Describe(what, why, group)` | how its calls read in [lists of calls](../usage/plan/plans.md#breakdown) | its name and values |
| `@Spends("scores-api")` | on the interface: the [allowance](allowances.md) its calls spend | – (required) |

<!-- /code-tabs -->

### Implement It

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

<sub>Example: [Football Scores API](../../README.md#example)</sub>

### Register It

Two things are wrapped by Steward: the Java HttpClient your class sends requests through, so each request is counted
from the API's response, and your class, so Steward knows which endpoint each call is.

<!-- tabs: on the docs site, these are tabs -->

#### In Spring Boot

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

<sub>Example: [Football Scores API](../../README.md#example)</sub>

#### Arguments

In the order `new AllowanceHttpClient(...)` takes them:

| # | Argument | What it is | Required |
|---|---|---|---|
| 1 | `client` | the Java HttpClient to wrap | yes |
| 2 | `steward` | the `Steward` that keeps the count ([Allowances](allowances.md)) | yes |
| 3 | `resource` | the allowance its requests spend (`"scores-api"`) | yes |
| 4 | `cost` | what a request costs until the API's response says; an endpoint's own `@Cost` comes first | yes |

<!-- /code-tabs -->

#### Without Spring Boot

Create `StewardEndpoints` once, wrap the HttpClient, then register your class and use what it returns:

<!-- code-tabs -->

```java
StewardEndpoints endpoints = new StewardEndpoints(steward);                                                    // once, for every API
HttpClient http = new AllowanceHttpClient(HttpClient.newHttpClient(), steward, "scores-api", 1);   // counts each request
ScoresApi scoresApi = endpoints.register(ScoresApi.class, new HttpScoresApi(http, json));      // use this, not your class
```

<sub>Example: [Football Scores API](../../README.md#example)</sub>

#### Arguments

In the order `new AllowanceHttpClient(...)` takes them:

| # | Argument | What it is | Required |
|---|---|---|---|
| 1 | `client` | the Java HttpClient to wrap | yes |
| 2 | `steward` | the `Steward` that keeps the count ([Allowances](allowances.md)) | yes |
| 3 | `resource` | the allowance its requests spend (`"scores-api"`) | yes |
| 4 | `cost` | what a request costs until the API's response says; an endpoint's own `@Cost` comes first | yes |

<!-- /code-tabs -->

Your app needs nothing from Spring.

<!-- /tabs -->

### Call It

```java
List<Fixture> fixtures = scoresApi.fixtures("PL");
EventOdds odds = scoresApi.odds("ev-123", List.of("h2h"), List.of("uk"));
MatchEvent event = scoresApi.event(9001, 3);
```

<sub>Example: [Football Scores API](../../README.md#example)</sub>

## Vendor SDK

### Define Endpoints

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

<sub>Example: [Football Scores API](../../README.md#example)</sub>

### Annotations

| Annotation | What it says | Default |
|---|---|---|
| `@Cost(1)` | what one call costs, before it's sent; on the interface, every method without its own ([any rule](../usage/plan/each-calls-values.md)) | learnt from the API's headers; 1 until then |
| `@CostEach` | on a parameter: the cost multiplies by its items (a list's size, a comma-separated text's parts, a number) | – |
| `@CountFrom(UsageShown.class)` | your class reads the API's remaining count from a response, so Steward's count follows it (only if the SDK shows it) | Steward counts each call at its `@Cost` |
| `@RunsAt(OPTIONAL)` | the [priority](../usage/spend/priorities.md) its calls run at (`OPTIONAL` by static import from `Priority`) | `NORMAL` |
| `@Pages(param = "page", atMost = 5, until = LastResultsPage.class)` | it comes a page at a time, until your class says the response was the last; `expect = SeasonSaved.class`: how many pages your class expects a call to take (empty: not known), counted before what Steward has learnt or `atMost` | one page |
| `@Stale(after = "6h")` | how long after it's fetched its data goes stale and it's due again: a duration or `forever` | always due |
| `@Stale(on = GameFinished.class)` | the [actions](../usage/plan/work.md#actions) it goes stale on; `now = true`: fetched straight away | never by an action |
| `@Describe(what, why, group)` | how its calls read in [lists of calls](../usage/plan/plans.md#breakdown) | its name and values |
| `@Spends("scores-api")` | on the interface: the [allowance](allowances.md) its calls spend | – (required) |

<!-- /code-tabs -->

An SDK sends each request itself and gives you back only the result, so Steward never sees the API's usage headers.
It counts each call at the endpoint's `@Cost` instead (1 if there's none). If the SDK's results do include the API's
count, such as a `usage()` with what's remaining, point `@CountFrom` at it (as on `odds` above), and Steward's count
follows the API's.

### Implement It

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

<sub>Example: [Football Scores API](../../README.md#example)</sub>

### Register It

<!-- tabs: on the docs site, these are tabs -->

#### In Spring Boot

Make your class a bean. Steward wraps it, so the `ScoresApi` your code is given is Steward's:

```java
@Bean
ScoresApi scoresApi(ScoresSdk sdk) {
    return new SdkScoresApi(sdk);
}
```

<sub>Example: [Football Scores API](../../README.md#example)</sub>

#### Without Spring Boot

Create `StewardEndpoints` once, then register your class and use what it returns:

```java
StewardEndpoints endpoints = new StewardEndpoints(steward);                                                    // once, for every API
ScoresApi scoresApi = endpoints.register(ScoresApi.class, new SdkScoresApi(new ScoresSdk()));  // use this, not your class
```

<sub>Example: [Football Scores API](../../README.md#example)</sub>

Your app needs nothing from Spring.

<!-- /tabs -->

### Call It

```java
List<Fixture> fixtures = scoresApi.fixtures("PL");
EventOdds odds = scoresApi.odds("ev-123", List.of("h2h"), List.of("uk"));
MatchEvent event = scoresApi.event(9001, 3);
```

<sub>Example: [Football Scores API](../../README.md#example)</sub>

For a one-off call you don't want to define, `steward.spend` checks and counts it:

```java
EventOdds odds = steward.spend("scores-api").cost(2).priority(Priority.OPTIONAL).run(() -> sdk.odds("ev-1", markets, regions));
List<Fixture> found = steward.spend("scores-api").costAtMost(1)
        .run(() -> sdk.search("Arsenal"), r -> r.isEmpty() ? 0 : 1);     // the cost from the response: nothing when empty
```

<sub>Example: [Football Scores API](../../README.md#example)</sub>

In Spring Boot, `@Spends(value = "scores-api", cost = 2)` on a bean's method does the same (`@Spends("scores-api")`
for 1).

<!-- /tabs -->
