## Why

Endpoints only go stale by age (`@StaleAfter`). Much real data goes stale when something happens instead: a game ends,
an order ships, a season starts. Apps then keep their own due rules beside Steward (the betting app's `RefreshPlan`),
and Steward's lists of calls read as method names, with no "what it's for" or group, so apps keep their own lists for
people to read too.

## What Changes

- **`@StaleOn(Event.class, …)`** on an endpoint: its calls go stale when that event happens. An event is any class
  the app writes (usually a record, e.g. `record GameFinished(String league, long team)`).
- **Matching by name:** an event's fields match the endpoint's parameters of the same name, so
  `GameFinished("PL", 57)` makes `results("PL", …)` and `squad(57)` stale, nothing else. An event with no fields makes
  every call of the endpoint stale. Fields that match none of the endpoint's parameters fail at start.
- **Raising one:** `endpoints.happened(event)`; in Spring Boot, publishing it as a Spring event does the same.
- **Kept across restarts** in the fetch log (no new table): an event that happened after a call was fetched makes it
  due until it's fetched again.
- **`@StaleAfter` and `@StaleOn` together:** due when either says so. Fetch rules and `StalenessPolicy` are unchanged.
- **`@Describe(what, why, group)`:** how a call reads in a calls list: "Premier League · results", what it's for, and
  the parameter it's grouped by. A `CallNames` bean turns parameter values into names ("PL" → "Premier League").
- **Not-due reasons in words:** "fetched 2 hours ago", "waiting for GameFinished" (or the app's `@Describe` words).
- **Docs:** Fetch → When It's Due covers `@StaleOn`; the annotations tables gain `@StaleOn` and `@Describe`.

## Capabilities

### Modified Capabilities
- `api-allowance`: endpoints go stale on events; calls lists read in the app's words.

## Out of Scope

- Due at times worked out from data (`@DueAt`): the app raises an event when it notices the time has passed.
- Events between apps or over the network: in-process only.
- The betting app's move: its own change (`steward-endpoints`), after this.

## Impact

New annotations `@StaleOn`, `@Describe`; `Endpoints.happened`; a `CallNames` interface; a Spring event listener.
Fetch log rows also note events (same table). Goes into 0.12 (not tagged yet). No new dependencies.
