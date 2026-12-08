# Proposal

## Why

Today an app tells Steward what its work costs by hand: an `Action` and `Cost` for each kind of work, `times(n)` or a
`Calls` list for how many, and its own checks for what's already saved. It's easy to miss a call or get a number
wrong, and every app that keeps a copy of an API's data writes the same "is it saved and fresh?" code. Spring already
describes an API once, as an HTTP service interface. If Steward reads that description, it knows every call the app
can make, which are due and what they cost, so estimates need no configuring, and it can keep "fetched" and "saved" in
step. Where the data is kept (table rows, a cache, JSON, anything) stays the app's choice.

## What Changes

- **Endpoints from Spring's HTTP service interfaces.** An interface registered with `@ImportHttpServices` (or built by
  hand with `HttpServiceProxyFactory` outside Spring Boot) is the API's description. The group's name is the
  allowance's name; Steward guards and counts the group's calls as it does any `RestClient`'s.
- **Where a call's values come from**, on the interface's methods:
  - `@ForEach(param, values)`: one call per value (`"@settings.leagues()"`, SpEL to the app's beans); with `atMost`
    for when the values aren't known yet ("up to 92") and `after` for the call that makes them known.
  - `@With(param, value)`: a parameter filled once for every call (the ticked markets).
  - `@Pages(param, atMost, until)`: a page loop whose length only the responses say.
- **What a call costs:** `@Cost(n)`, or `@Cost("#markets.size() * #regions.size()")` over the call's arguments, or
  learnt from the API's headers (1 until then). Always checked against the headers afterwards.
- **When a call is due:** `stale-after` rules by path in `application.yaml`, and a **fetch log** of when each call
  (method and arguments) was last fetched and saved, kept with Steward's count (`database` or `memory`).
- **`@SaveWith`**: after a successful response Steward hands it to the app's saver (a Spring Data repository, or a
  bean method), then logs the fetch, together. A failed save logs nothing and leaves the call due. An optional `has`
  check says whether the saved data is still there. Steward never maps or stores the data itself.
- **Reading:** `endpoints.read(ScoresApi::fixtures, "PL", () -> fixtures.findByLeague("PL"))` fetches first only if due,
  then runs the app's reader; `readWithInfo` also gives the age and whether it fetched or is stale. Overrides:
  `Endpoints.refetch(...)`, `Endpoints.savedOnly(...)`, `endpoints.evict(...)`, a freshness for one read, a
  `StalenessPolicy` bean. `stale-if-low`: when only the reserve is left, a due read uses the saved data.
- **Plans from endpoints:** `steward.plan().add(endpoints.calls(ScoresApi::fixtures))`: every call, the due ones
  counted (all with `all()`); `estimate()`, `breakdown()` and `confirmation()` as now; `due()` lists the due calls;
  `run()` fetches and saves each due one, in `after` order. `@StepByStep` lets a run or What Fits cut an endpoint's
  calls in order. Repeated work keeps `every(...).over(...)`; `forEach(param, items).times(n)` for a call repeated per item.
- **Warnings:** a call through the client that isn't any interface method; a not-due endpoint called directly again
  and again; a `@Cost` that disagrees with the API's headers.
- **Docs:** a usage section for endpoints, with the data kept three ways (table rows with Spring Data JDBC, an
  in-memory cache with Spring's Cache, and anything else), and the rule that the fetch log and the data should last
  as long as each other.
- `Action`, `Cost`, `times`, `Calls`, `spend` and the interceptor stay as they are, for apps that don't use HTTP
  interfaces or only want counting.

## Capabilities

### New Capabilities
None.

### Modified Capabilities
- `api-allowance`: endpoints from HTTP interfaces, their values and costs, the fetch log, savers, reads and plans
  from endpoints.

## Out of Scope

- Steward mapping or storing the data (the app's saver does), and Steward's own response cache (superseded).
- Grouping several endpoints as one unit of work (a live match's live, stats and events).
- Freshness from the API's `Cache-Control` or `ETag`.
- Filling an empty fetch log at start-up (`learn-on-start`): estimates no longer need it.
- Scheduling: the app's own `@Scheduled` methods and buttons call `run()` or `read`.
