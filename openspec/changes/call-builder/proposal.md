# Proposal

## Why

Calls made without an interface (a vendor's SDK, Java's `HttpClient`, any other work) go through three `spend`
overloads whose fourth argument changes meaning between forms, and they get nothing of what endpoints learnt: no
stale-after, so every call is sent even when the data saved last time is still good. One builder reads plainly, takes
options as they're needed, and brings stale-after to these calls.

## What Changes

- **`steward.call(resource)`**: a builder for one call. `.cost(n)` (default 1), `.importance(Priority)`, then
  `.run(() -> sdk.fixtures("PL"))`: checked before it runs, counted after, as `spend` is today.
- **A cost from the response**: `.atMost(most).run(call, response -> cost)`: checked at the most, counted at what the
  response says (such as nothing for an empty one). Replaces `spend(resource, most, call, cost)`.
- **Stale-after without an interface**: `steward.call(resource, name, args...)` names the call, so Steward's fetch log
  (`steward_fetch`, as endpoints use) knows when it was last fetched. With `.staleAfter(Duration)` and
  `.fetch(call, saver)`, `.read(reader)` fetches and saves only when the data is stale (or `.has(...)` says it's gone),
  then reads your copy. `stale-if-low` applies, as for endpoint reads.
- **The three `spend` forms are deprecated** until 1.0, and do what they do now.
- **Docs**: the Vendor SDK and Java's HttpClient tabs use the builder, with its methods listed under the example.

Out of scope: plans and estimates of calls that haven't been made yet (they need the list of calls, which only an
interface's `@ForEach` gives; a later `.forEach` is in `docs/ideas.md`); `readWithInfo` and `evict` for named calls;
`@Spends`, which is unchanged; the guard (`AllowanceInterceptor`, `AllowanceHttpClient`), unchanged.

## Capabilities

### New Capabilities

### Modified Capabilities
- `api-allowance`: calls made without an interface through one builder, including stale-after; the `spend` forms kept
  until 1.0.

## Impact

- **Code**: a new public `CallBuilder` in the core (plain Java: no Spring, so `NoSpringTest` holds); one `call(...)`
  method pair on `Steward` (which is at 596 of its 600 lines, so the work lives in the builder); `spend` deprecated.
- **Fetch log**: written by named calls too, keyed as `name(args)` beside endpoints' `ScoresApi.name(args)`; no schema
  change.
- **Apps**: nothing breaks; the betting app moves off `spend` when it's next touched.
