# Proposal: Prices From Steward

## Why

An app's settings page shows what each choice costs ("· 1 credit", "2 calls per refresh", "24 credits per match result
refresh"). Today the page works those numbers out itself and only asks Steward to word a total it already counted, so
the page has to know every API's prices. Steward knows them (each endpoint's `@Cost` and `@CostEach`, each action
class's `cost()`, what's been learnt); it should answer them. Also, a calls list's total is its number of due calls
times the action's cost per unit, which is wrong once calls cost different amounts (a match result call is 2 credits,
an extra-markets call one per market).

## What Changes

- **A calls list prices each call:** every item in a calls answer carries its own cost, and the answer's total is the
  sum of the due ones ("24 credits"), the action's "up to" kept.
- **The price of an action from its fields:** `Actions.price(action, fields)` and `GET {base}/actions/{action}/price?{fields}`
  answer what one run of an action class costs with those values, worded: `live-refresh?commentary=true` → "3 calls",
  `extra-markets?markets=btts` → "1 credit", `bet-window?markets=h2h,btts&units=3` → "6 credits". No calls, nothing
  held. A declared action takes `units` as now.
- **A plain `Calls.Call` keeps working:** it costs the action's cost per unit, as today, unless it says its own.

## Capabilities

### Modified Capabilities
- `api-allowance`: calls answers price each call; actions are priced from their fields, in Java and on the web API.

## Impact

`Calls` (`Call`, `Item`, `Answer`), `EndpointCalls` (each call's cost), `Actions`, `TypedActions`, `StewardWebController`,
README (Web API, Calls), CHANGELOG. The betting app's change `settings-costs-from-steward` uses it.

**Out of scope:** the template's Show API Costs badges (they price units a page gives; a later change); learnt costs
for an action's fields (the declared cost is used, as estimates do today).
