## Context

`Action` is a record (resource, name, cost, mode, priority, upTo, holds); plans, runs, learnt costs and confirmations
work on it. Endpoints already turn each method into an `Action` (`EndpointCalls.action()`). `Endpoints.state` decides
due from the fetch log (`steward_fetch`), `@StaleAfter`, fetch rules and `StalenessPolicy`; `evict` deletes a row.
`Actions` (web-api) finds actions and calls lists by name.

## Decisions

1. **A class is turned into the `Action` Steward already knows.** `StewardAction` is a marker (no methods). For a
   costed class, its `@StewardApi`, `@Cost`, `@Importance` and `@StepByStep` give the `Action`'s resource, cost,
   priority and mode; its name is the class name in kebab case (`LiveRefresh` → `live-refresh`). Plans, runs, learnt
   costs and confirmations are unchanged underneath. `run(StewardAction, settings, work)` keeps the settings a learnt
   cost depends on.
2. **Fields are read by name, never by meaning:** record components, else public fields. A `Collection` field matches
   each of its values. Worked out once per (action class, endpoint) at start; a class with fields that fill none of
   the endpoint's parameters fails the start, naming both.
3. **Happened = published, or run to the end.** `steward.run` publishes its action when the work returns without
   throwing; a refused or failed run doesn't.
4. **Stored as fetch-log rows.** Publishing writes, for each endpoint listening, a row keyed
   `on:GoalApi.results(league=PL)` with the time. `state` reads the row for its own values: an action newer than the
   fetch makes it due ("GameFinished since it was fetched"). Same table: no migration in apps that make it themselves.
5. **`now = true`:** after the rows are written, the matching calls are fetched at once through the normal plan
   (priority, allowance, What Fits). What doesn't fit stays due, with a warning; it never spends the reserve unless
   the endpoint is essential.
6. **Chained costs:** `Plan.add(action)` adds the `now = true` calls it would set off, worked out from the action's
   values and each endpoint's cost (fixed, learnt, pages up to `atMost`), recursively. Loops are refused at start
   (a graph of action class → endpoints with `now` → their own actions).
7. **Spring events:** an `ApplicationListener` passes published payloads that are `StewardAction`s to `publish`; others
   are ignored.
8. **Web API:** `/actions/{kebab-name}/confirmation` builds the action from query parameters by field name (Spring's
   conversion); costed classes are found by scanning the app's packages (`AutoConfigurationPackages`) for
   `StewardAction`s, or given to `Actions.of` outside Spring Boot. Names must be unique, as now.
9. **`@Describe(what, why, group)`** in plain words, no expressions; the label is the values' names plus `what`;
   `CallNames` (`String name(String param, Object value)`) gives names, else the values as they are.

## Risks / Trade-offs

- An app that forgets to publish an action never refetches: `@StaleAfter` beside it is a backstop; documented.
- `now = true` spends without a button: shown in calls lists and estimates, limited by the allowance and priorities.
- Fetch-log rows grow with distinct values (one per league, per team): bounded by the app's data.
