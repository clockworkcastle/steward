# Each Call's Values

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

<sub>Example: [Football Scores API](../../../README.md#example)</sub>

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

<sub>Example: [Football Scores API](../../../README.md#example)</sub>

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

<sub>Example: [Football Scores API](../../../README.md#example)</sub>
