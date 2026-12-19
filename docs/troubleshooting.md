# Troubleshooting

When something looks wrong, Steward tells you in one of three ways:

- **A warning** – something doesn't add up, such as its count and the API's, but calls go on. Read the warnings
  below, and fix the cause.
- **An error** – a mistake in how it's set up. The app doesn't start, and the start-up failure names what's wrong:
  there's nothing to catch, only the setup to fix.
- **A refused call** – the allowance can't take it. Your code gets a `Steward.Refused` where it made the call, which
  you can [handle](usage/spend/when-a-call-is-refused.md) in a web request or a scheduled job.

## Reading Warnings

```java
List<Steward.Warning> warnings = steward.balance("scores-api").warnings();   // empty when all is well
warnings.forEach(w -> log.warn("scores-api: {}", w.text()));
```

<sub>Example: [Football Scores API](../README.md#example)</sub>

They're also on the [Actuator Endpoint](monitoring.md#actuator-endpoint) (`/actuator/steward`), and counted by the `steward.warnings`
[meter](monitoring.md#metrics), for an alert.

## Warnings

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
| The API refused a call as its allowance is used up: nothing is sent until … | The [API said no](configuration/allowances/when-the-api-refuses-a-call.md) | Nothing: it clears at that time |
| Couldn't read the API's count: its usage check failed, … | The usage endpoint is down or `usage()` is wrong | Check `usage()`; Steward counts on meanwhile |
| At this rate it runs out around 24 Dec, 7 days before it resets. | Spending faster than the allowance lasts (once a tenth of the period has gone) | Spend less, or a bigger plan |
| Possibly "ScoresApi.odds" costs about 8 credits, not 4 as its @Cost says. | An [endpoint](configuration/endpoints.md)'s `@Cost` is wrong | Fix the expression |
| 3 calls through scores-api's client today weren't any ScoresApi method | Code calls the API around the interface | Call it through the interface |
| ScoresApi.fixtures(PL) called 12 times today while fresh: read it from where it's saved | Code calls the API where it should [read](usage/fetch/reading.md) | `endpoints.call(...).read(...)`, or your own store |
| Ran out on 4 of the last 7 days (around 18:10): about 1,400 calls a day would cover what was asked for. | The allowance keeps running out (3 or more of the last 7 periods) | A plan of about that size, or less work; it counts what was refused, so it may be a little low |

## Errors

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
