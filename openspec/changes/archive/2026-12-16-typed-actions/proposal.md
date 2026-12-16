## Why

Endpoints only go stale by age (`@StaleAfter`), but much data goes stale when something happens: a game ends, an
order ships, a season starts. Apps then keep their own due rules beside Steward. Actions are declared as strings
(`Action.of("goal-api", "squads", Cost.each(1))`), so a typo isn't caught and nothing can refer to an action safely.
And Steward's calls lists read as method names, so apps keep their own lists for people to read.

## What Changes

- **Actions as classes.** Anything the app does or notices is a class implementing the marker `StewardAction`, usually
  a record whose fields say what it's about: `record GameFinished(String league, long game, List<Long> team)`.
- **Costed actions** also carry `@StewardApi("goal-api")` and `@Cost(2)` (and `@Importance`, `@StepByStep`, as on
  endpoints). Steward prices, confirms and runs them: `steward.run(new LiveRefresh(42, "PL"), work)`.
- **Free actions** carry nothing more. The app announces them: `steward.publish(new GameFinished(…))`; in Spring Boot,
  publishing one as a Spring event does the same.
- **Endpoints are actions too**, as today (each method is one).
- **`@StaleOn(GameFinished.class)`** on an endpoint: its matching calls go stale when that action happens (published,
  or run to the end). **`now = true`** fetches them straight away, within the allowance and at the endpoint's priority.
- **Matching by name:** an action's fields match the endpoint's parameters of the same name; a field holding several
  values matches each. An action with no fields matches every call.
- **Estimates and confirmations include what an action sets off** with `now = true`; free actions get an estimate
  too when they set off fetches. Only action classes can be named, so a fetch never sets off another: one step, no loops.
- **Start-up check:** an action named by `@StaleOn` whose fields fill none of the endpoint's parameters fails the
  start, naming both.
- **Kept across restarts** in the fetch log (no new table): an action that happened after a call was fetched leaves it
  due until it's fetched again.
- **`@Describe(what, why, group)`** and a `CallNames` bean (`endpoints.useNames(…)` outside Spring Boot): calls lists in the app's words ("Premier League ·
  results"), with reasons in words ("fetched 2 h ago", "waiting for GameFinished").
- **Web API:** actions by class name in kebab case, fields as query parameters
  (`/actions/live-refresh/confirmation?game=42&league=PL`).
- **`Action.of(…)` keeps working until 1.0,** like the other old forms.
- **Docs:** an Actions page, When It's Due with `@StaleOn`, the annotation tables, the web API, Troubleshooting.

## Capabilities

### Modified Capabilities
- `api-allowance`: actions as classes; stale on actions; chained costs; calls lists in the app's words.

## Out of Scope

- Due at times worked out from data: the app publishes an action when it notices the time has passed.
- Actions between apps or over the network: in-process only.
- Code that reacts to an action without fetching (an alert, say): a Spring `@EventListener` already does it.
- Moving Quartermaster's and the betting app's actions over: their own changes, after this.

## Impact

New: `StewardAction`, `@StaleOn`, `@Describe`, `CallNames`, `Steward.publish`, `run(StewardAction, …)`, a Spring
listener. `Actions` and the web API take action classes beside `Action` values. Fetch log rows also note actions
(same table). Into 0.12 (not tagged yet). No new dependencies.
