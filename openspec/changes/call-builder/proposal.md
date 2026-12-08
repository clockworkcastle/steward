# Proposal

## Why

Calls made without an interface (a vendor's SDK, Java's `HttpClient`, any other work) get only "checked and counted",
through three `spend` overloads whose fourth argument changes meaning between forms. Everything else endpoints give
(stale-after, saving, pages, for-each values, plans and estimates of calls not made yet) needs a Spring HTTP interface.
An app using an SDK should be able to describe its calls by hand and get the same.

## What Changes

- **A call defined by hand**: `steward.call("scores-api", "fixtures")` with `.fetch(league -> sdk.fixtures(league))`,
  then any of what an interface method's annotations say: `.cost(...)` (a number, or from its argument), `.importance(...)`,
  `.staleAfter(...)`, `.saveWith(...)` and `.has(...)`, `.pages(atMost, last)`, `.forEach(values)` with `.upTo(...)` and
  `.after(otherCall)`, `.stepByStep()`. Defined once (a field or a bean), used anywhere.
- **Using it**, as endpoints are used: `.call("PL")` (sent, counted, saved, noted), `.read("PL", reader)` and
  `.readWithInfo(...)` (fetched only when stale), `.evict("PL")`, and `.calls()` as plan work: `estimate()`,
  `breakdown()`, `confirmation()`, `due()`, `run()`, with `forEach(items)` and `times(n)`.
- **The rest endpoints have, for these calls too**: a `stale-after` rule in `application.yaml` matched by call name
  (`- call: fixtures`) as well as by path, so it changes without a rebuild; the `StalenessPolicy` bean;
  `Endpoints.refetch(...)` and `savedOnly(...)`; the warning for a call made directly again and again while it isn't
  stale.
- **The API's own numbers from an SDK**: `.countFrom(response -> remaining)` passes on what an SDK shows of the API's
  count, so costs are learnt and a wrong cost is warned about, as from headers. An SDK that hides them can't.
- **Java's HttpClient keeps its wrapper**: the wrapped client counts each request from its headers; a hand call made
  through it isn't counted twice.
- **A one-off call**: `steward.call("scores-api").cost(2).importance(...).run(() -> sdk.x())`, and a cost from the
  response with `.costAtMost(100).run(call, response -> cost)`.
- **The three `spend` forms are deprecated** until 1.0, doing what they do now.
- **Docs**: the Vendor SDK and Java's HttpClient tabs use it, its methods listed under the example; the "what doesn't
  carry over" lines go, except what still can't: learning a cost from headers an SDK hides.

Out of scope: moving endpoints themselves onto this engine (they keep their own, sharing the fetch log); `@Spends`, and
the guard (`AllowanceInterceptor`, `AllowanceHttpClient`) beyond not counting a call twice. The one thing these calls
can't have is what an SDK hides: its responses' usage numbers.

## Capabilities

### New Capabilities

### Modified Capabilities
- `api-allowance`: calls defined by hand, with everything an interface method has; one-off calls; the `spend` forms
  kept until 1.0.

## Impact

- **Code**: new public core classes (plain Java, no Spring, so `NoSpringTest` holds): the builder and its calls as plan
  work; `Plan.run()`/`due()` take either kind of calls; `steward.call(...)` on `Steward` (at 596 of 600 lines: the
  deprecated `spend` bodies shrink to make room).
- **Fetch log**: hand calls noted as `name(arg)`, beside endpoints' `Api.name(args)`; no schema change.
- **Apps**: nothing breaks; the betting app moves off `spend` when it's next touched.
