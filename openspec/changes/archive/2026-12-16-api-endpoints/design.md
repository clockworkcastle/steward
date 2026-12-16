# Design

## Context

Steward's core (allowances, counting, priorities, plans over `Action`, `Job` and `Calls`) runs in any Java app; Spring
Boot sets it up. Spring Framework 7 registers HTTP service interfaces as beans (`@ImportHttpServices`, groups set
under `spring.http.serviceclient.<group>`); `HttpServiceProxyFactory` builds them by hand anywhere. The betting app
keeps its API data in its own tables and works out by hand what's due and what it costs.

## Goals / Non-Goals

**Goals:**
- Estimates with no counts or costs configured.
- "Fetched" and "saved" in step: "not due" means the data really is there.
- Where the data is kept is the app's choice.
- Spring's own tools wherever they fit; every layer optional; the core stays free of Spring.

**Non-Goals:** mapping data, storing data, scheduling, a second HTTP client.

## Decisions

### Endpoints
- **The API is on an `Endpoints` bean**, not on `Steward`: `endpoints.read`, `endpoints.calls`, `endpoints.evict`,
  `Endpoints.refetch` and `Endpoints.savedOnly`. Endpoints stay a separate, optional layer (they need Spring's jars),
  and `Steward.java` stays within its 600 lines. Outside Spring Boot: `new Endpoints(steward, beansByName)`.
- **The interface is the endpoint list.** In Spring Boot, Steward finds the registered HTTP service groups and adds
  its interceptor to each group's `RestClient` through Spring's group configurer; a group without an allowance of the
  same name is left alone. Outside Spring Boot, `endpoints.register(ScoresApi.class, api, "scores-api")` registers an
  interface built by hand, with the values as suppliers.
- **A call** is a method and its arguments (`fixtures(PL)`). Two methods on one path (extra markets, a bet window)
  are separate calls with separate fetch log entries: different work, different priorities.
- **Method references, typed:** `endpoints.calls(ScoresApi::fixtures)` takes a serializable functional interface and
  reads the method from it, as Spring Data's `TypedPropertyPath` does. Two overloads with the same number of
  parameters are refused at start-up, naming them.
- **`after`** names a method of the same interface as a string (annotations can't hold method references), checked at
  start-up; an unknown name or a loop stops the start, naming it.

### Values and costs
- **SpEL** for `@ForEach`, `@With`, `@Cost`, `atMost` and `until`, with the app's beans (`@settings`) and the call's
  arguments (`#markets`) or response (`#response`). Every expression is parsed at start-up; a bad one stops the start.
- **`@ForEach` values** are read each time a plan, check or read needs them. Empty values with `atMost` mean "not
  known yet": the estimate counts `atMost`, worded "up to", at its most. Empty without `atMost` means no calls.
- **`@Pages`**: the first page is called; later pages while `until` is false and the limit isn't reached. A call's
  page count is learnt (average of its last 10 once there are 3); until then the estimate counts `atMost`.
- **Costs:** `@Cost` first; else the learnt cost per method (from the change in the API's remaining count, as runs
  learn today); else 1. When `@Cost` and the headers disagree by more than a third, a warning names the method.

### Fetch log and savers
- **Fetch log:** `steward_fetch(resource, method, args, pages, fetched_at)`, created with Steward's other tables;
  memory mode keeps a map. `args` is the call's arguments as text, without parameters named like keys (`key`, `apiKey`,
  `api_key`, `token`), which are never stored.
- **`stale-after` rules** by path, Spring's `PathPattern`, first match wins. A method with no rule is always due: its
  calls are counted but never skipped. Steward warns at start-up about a method with `@SaveWith` and no rule.
- **`@SaveWith`**: SpEL with the response (`#response`) and the call's arguments by name, such as
  `"@fixtureRepository.saveAll(#response)"` (a Spring Data repository) or `"@squadSaver.save(#id, #response)"`; one form
  for every kind of store. Order: the HTTP call (no transaction), then the save and the fetch
  log in one short transaction (`TransactionTemplate`), so SQLite's single writer is never held across a call. A save
  that throws rolls back, logs nothing, and the call stays due; the exception reaches the caller.
- **Any call of a `@SaveWith` method** saves and logs, whether from `run()`, `read` or the app's own code.
- **`has`** is a bean method taking the call's arguments; when it says false, the call is due whatever the log says.

### Reads
- `read(method, args…, reader)` and `readWithInfo` check due (log age, `has`, `StalenessPolicy`), fetch if due and
  affordable, then run the reader. Due but not affordable: with `stale-if-low` and saved data within it, the reader
  runs on the saved data (`stale()` true); else `Refused` with the usual reason.
- `Endpoints.refetch` and `Endpoints.savedOnly` are ScopedValues, as `Steward.at` is. `evict` removes the log entry.
- `StalenessPolicy` is an optional bean: given the method and arguments, it returns a freshness or null (use the rule).

### Plans
- An endpoint's calls are work like `Calls`: due ones counted, all after `all()`; `breakdown()` lists them, with
  "list known after fixtures" for `atMost`; `due()` returns them.
- `run()`: checks the plan as `estimate()` does, then makes each due call through the interface (so savers run), in
  `after` order, re-listing values after the call they depend on. All-or-nothing unless the endpoint is
  `@StepByStep`, which stops where the allowance can't take the next call and says so.
- `forEach(param, items).times(n)` on `endpoints.calls(...)`: a call per item, n times each (bet windows: games × windows).

## Risks / Trade-offs

- **More moving parts** (scanning, SpEL, the log, savers) → each optional; every expression and rule checked at start-up.
- **The fetch log and the app's data drifting** (an in-memory cache with `store: database`) → documented pairing, and `has`.
- **Only HTTP service interfaces get endpoints** → other clients keep the core (`Action`, `Calls`, `spend`); Dropwizard
  apps use Spring's jars for that API's client.
- **Steward.java's 600-line limit** → endpoints live in their own classes (`Endpoint`, `Endpoints`, `EndpointCalls`), with
  the fetch log in `AllowanceStore` (default methods, so custom stores keep compiling).

## Migration

None required: everything is new and optional. The betting app moves one part at a time, fixtures first, keeping its
tables; its own due checks and `Calls` lists go as each part moves.
