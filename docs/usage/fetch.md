# Fetch

With the API's calls [described as an interface](../configuration/endpoints.md#define-endpoints), Steward knows every call your app can make: which are due,
what they'll cost and whether they fit, so estimates need no counts or costs from you, and "fetched" and "saved" stay
in step, wherever you keep the data. Your code calls `scoresApi.fixtures("PL")` as usual; the `StewardEndpoints` bean reads,
and plans take its calls. Here's the [example](../../README.md#example)'s whole interface, with Steward's annotations: what's true of
each endpoint ([APIs](../configuration/endpoints.md#define-endpoints)), and which calls your app makes and where their responses go (this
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

<sub>Example: [Football Scores API](../../README.md#example)</sub>


- **[When It's Due](fetch/when-its-due.md)** – when a saved call goes stale and is fetched again.
- **[Keeping The Data](fetch/keeping-the-data.md)** – where each response is saved.
- **[Reading](fetch/reading.md)** – reading what's saved, fetching first when it's due.
- **[Searches](fetch/searches.md)** – calls nobody can plan.

## Annotations

| Annotation | What it sets | Required | Default |
|---|---|---|---|
| `@ForEach(param, values, atMost, after)` | one call per value (no `param`: each value's fields fill the parameters of the same names); `atMost` while not known yet; the call that makes them known | no | one call |
| `@SaveWith(value, has)` | where the response goes; whether it's still there | no | not saved |
| `@StepByStep` | a plan may make some of its calls, in order | no | all or none |
| `@With(param, value)` | a parameter the same for every call | no | none |

The rest are explained with [Endpoints](../configuration/endpoints.md).

<!-- /code-tabs -->

These are Steward's annotations, added to the methods of Spring's interface, as `@Cacheable` or `@Transactional` are
added to a method: Spring reads its own (the path, the parameters) and Steward reads its own. Without them, the
interface is a plain Spring client whose calls are still checked and counted.

```java
endpoints.call(ScoresApi::fixtures, "PL").read(() -> fixtures.findByLeague("PL"));   // fetches first only if due
steward.plan().add(endpoints.calls(ScoresApi::fixtures)).estimate();           // "2 calls · 902 remaining · fits 451 times"
```

<sub>Example: [Football Scores API](../../README.md#example)</sub>

Any endpoint can also be named by writing its call on a stand-in, which only records which one it is: the only way
for one with more than three parameters. A value you write is the same for every call it lists; null (or 0, false)
leaves that parameter to `@ForEach`, `@With` or `forEach`:

```java
endpoints.calls(ScoresApi.class, api -> api.odds(null, null, null));                  // any number of parameters
endpoints.call(ScoresApi.class, api -> api.odds("ev-1", markets, regions)).read(() -> saved.odds("ev-1"));
```

<sub>Example: [Football Scores API](../../README.md#example)</sub>

To list calls your app works out itself, give them as records whose fields fill the parameters of the same names,
and name the list after one of your [action classes](plan/work.md#actions), so it reads and prices as that action (each call
still at its own cost):

```java
record Upcoming(String event) { }

Calls bettingWindow = endpoints.calls(ScoresApi.class, api -> api.odds(null, List.of("h2h", "totals"), List.of("uk")))
        .forEach(List.of(new Upcoming("ev-1"), new Upcoming("ev-2")))
        .as(BetWindow.class);                       // "bet-window", its priority; 2 calls of 2 credits
```

<sub>Example: [Football Scores API](../../README.md#example)</sub>

A call's label shows only what differs between its calls ("ev-1", "ev-2"), in your words with `CallNames`.

Each call in a calls list's breakdown carries its own cost (an endpoint's, from `@Cost` and `@CostEach`), and the breakdown's total
adds the due ones up: a list of 12 calls at 2 credits reads "24 credits". A plain `Calls.Entry` costs the action's cost
per unit, unless you give it its own (its last argument).
