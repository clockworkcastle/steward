## Context

`Endpoints.state(e, args)` decides due from the fetch log (`steward_fetch`: resource, call key, fetched at, pages),
`@StaleAfter`, fetch rules and `StalenessPolicy`. `evict` deletes one call's row. `EndpointCalls.calls()` labels each
call with its key ("GoalApi.results(PL)") and no why or group.

## Decisions

1. **Events are the app's own classes,** not strings: a typo is a compile error and the IDE finds every raise and
   listener. Steward reads their fields (record components, else public fields) by name, never their meaning.
2. **Match by parameter name.** At start, for each `@StaleOn` class, Steward works out which of the endpoint's
   parameters it fills; a class with fields that fill none fails the start, naming both.
3. **Stored as fetch-log rows.** `happened(event)` writes, for each endpoint listening, a row keyed
   `event:GoalApi.results(league=PL)` with the time. `state` reads the row for its own values: an event newer than the
   fetch makes it due, with "GameFinished since it was fetched". Same table, so no migration in apps that make it
   themselves (Quartermaster); rows are tiny and one per endpoint and value.
4. **Spring events:** an `ApplicationListener<PayloadApplicationEvent<?>>` (and plain `ApplicationEvent` subclasses)
   passes any event whose class some `@StaleOn` names to `happened`. Others are ignored cheaply (a set lookup).
5. **`@Describe(what, why, group)`**: plain words, no expressions. The label is the values' names plus `what`
   ("Premier League · results"); `group` names a parameter whose name is the group. `CallNames` (a plain interface,
   `String name(String param, Object value)`, a bean in Spring Boot) gives names; without it, values as they are.
6. **Reasons in words:** not due by age: "fetched 2 hours ago"; waiting: "waiting for GameFinished"; due by an event:
   "GameFinished since it was fetched". Paged calls keep "page 2 of up to 5".

## Risks / Trade-offs

- An app that forgets to raise an event never refetches: documented, and `@StaleAfter` alongside gives a backstop.
- Event rows grow with distinct values (one per league, per team): bounded by the app's own data.
