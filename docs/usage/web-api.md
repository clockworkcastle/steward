# Web API

What your pages need to show an allowance: each API's balance, how heavy a run is, whether to ask before work that
costs, and the calls an action would make. It only reads and plans: nothing here calls the API, spends or holds
anything.

<!-- tabs: on the docs site, these are tabs -->

## In Spring Boot

A Spring Boot web app (Spring MVC) gets it with nothing to write. It's served under `/allowances`:

| Request | Answers |
|---|---|
| `GET /allowances` | Every allowance's [balance](spend/balance.md) |
| `GET /allowances/{resource}` | One allowance's balance |
| `GET /allowances/{resource}/level?each=&low=&medium=` | How heavy a run costing `each` is: None, Low, Medium or High, how many a period covers and how many more fit now (`left`) |
| `GET /allowances/actions/{action}/estimate?units=&settings=` | Whether to ask before one action runs, and the choices |
| `GET /allowances/actions/{class}/estimate?{fields}` | The same for an [action class](plan/work.md#actions), such as `live-refresh?game=42&league=PL`, with what it sets off |
| `GET /allowances/actions/{action}/estimate?calls=due` | The same, priced from the action's own [calls list](plan/work.md#calls): the due calls, each at its own cost (`calls=all`: every call, as from fresh) |
| `POST /allowances/estimate` | The same for several actions as one [plan](plan/plans.md), from `[{action, units}]`; a part with no units (`{action}`, or `{action, calls: "all"}`) is priced from its calls list |
| `GET /allowances/actions/{action}/calls` | The calls an action would make, from its [`Calls`](plan/work.md#calls) bean |
| `GET /allowances/actions/{action}/price?units=&{fields}` | What an action costs, worded ("2 credits"): an [action class](plan/work.md#actions) from its fields, such as `extra-markets?markets=btts,totals`; no calls |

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

<sub>Example: [Football Scores API](../../README.md#example)</sub>

To serve it somewhere else, or not at all:

<!-- code-tabs -->

```yaml
steward:
  web:
    base-path: /api/allowances  # served here instead of /allowances
```

<sub>Example: [Football Scores API](../../README.md#example)</sub>

### Options

| Option | What it does | Default |
|---|---|---|
| `steward.web.base-path` | Where the web API is served | `/allowances` |
| `steward.web.enabled` | `false`: no web API at all | `true` |

<!-- /code-tabs -->

The responses are Steward's own JSON. If your API wraps its responses in a format of its own, turn the web API off and
response from `StewardActions` in your own controller, as the Without Spring Boot tab shows. The endpoints have no security of their own:
your app's security covers them like any other URL.

## Without Spring Boot

Every response comes from `StewardActions`, which is plain Java. Make one from your calls lists and action classes, and serve
its responses with whatever web server your app uses:

<!-- code-tabs -->

```java
StewardActions actions = StewardActions.of(steward, List.of(squadsCalls), List.of(Fixtures.class, Squads.class));
Estimate e = actions.estimate(Ask.of("squads").units(75));   // affordable? ask first? e.ask(), e.why(), e.choices()
```

<sub>Example: [Football Scores API](../../README.md#example)</sub>

### Methods

| Method | Answers |
|---|---|
| `estimate(action, units, settings)` | The estimate for one action; `settings` is what its learnt cost depends on, or `null` |
| `estimate(parts)` | The same for several actions as one plan, all on one API |
| `calls(action)` | The calls the action would make |
| `action(name)` | The declared action |

<!-- /code-tabs -->

<!-- /tabs -->
