# When It's Due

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

<sub>Example: [Football Scores API](../../../README.md#example)</sub>

To change it without a rebuild (busier on match days, say), an allowance's `fetch` rule overrides it, by path:

```yaml
steward:
  allowances:
    scores-api:
      fetch:
        - path: /fixtures/**
          stale-after: 30m
```

<sub>Example: [Football Scores API](../../../README.md#example)</sub>

Staleness that needs logic, such as "a past season never changes", is a `StalenessPolicy` bean, asked before both.

Data that goes stale when something happens, rather than with age, is `@Stale(on)` an [action](../plan/work.md#actions): its calls go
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

<sub>Example: [Football Scores API](../../../README.md#example)</sub>

- **Matched by name** – an action's fields match the endpoint's parameters with the same names, so
  `GameFinished("PL", 5512, [64, 65])` makes `results("PL")`, `squad(64)` and `squad(65)` due, and nothing else. A
  field holding several values matches each; an action with no fields matches every call.
- **Due until fetched** – it's kept in the fetch log, so it lasts over a restart.
- **`now = true`** – fetched as soon as the action happens, at the endpoint's priority and within the allowance; what
  doesn't fit stays due, with a warning. Without it, nothing is spent until the data is next needed.
- **With `@Stale(after)`** – due when either says so.
