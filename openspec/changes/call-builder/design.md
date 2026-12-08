# Design

## Context

`Steward.spend` has three overloads (`Steward.java`, at 596 of its 600 lines). Endpoints already have a fetch log
(`AllowanceStore.readFetch/writeFetch`, plain JDBC or memory, so core), stale-after and `stale-if-low`, but that logic
lives in `Endpoints`, which needs Spring's jars. The builder must stay in the core: an app with no Spring jar uses it
(`NoSpringTest`).

## Goals / Non-Goals

**Goals:** one builder for calls without an interface; stale-after for them on the same fetch log; the `spend`
overloads kept as thin deprecated wrappers.

**Non-Goals:** plans of unseen calls; `readWithInfo`/`evict` for named calls; page loops; changing `@Spends` or the guard.

## Decisions

- **Shape.** `steward.call(resource)` and `steward.call(resource, name, Object... args)` return a `CallBuilder`
  (immutable; each option returns a new one, like `Action`). Options: `cost(long)`, `atMost(long)`,
  `importance(Priority)`, `staleAfter(Duration)`, `has(BooleanSupplier)`. Ends: `<T> T run(Supplier<T>)`,
  `<T> T run(Supplier<T>, ToLongFunction<? super T> costFrom)` (needs `atMost`), and
  `<R> Fetching<R> fetch(Supplier<R> call, Consumer<? super R> save)` whose `<T> T read(Supplier<T> reader)` ends a
  stale-after read. A typed `fetch(...).read(...)` keeps the response type between the call and the saver, which a
  builder holding `Object` couldn't.
  *Alternatives:* one terminal `read(fetch, save, reader)` (three lambdas in a row read badly); `cost` taking a
  function (needs the response type before `run`).
- **Names.** `call`, not `spend`: it reads as the thing being described, and frees `spend` for its deprecation.
  `importance`, as `@Importance` on endpoints. `staleAfter`, as `@StaleAfter`.
- **Fetch-log key.** `name(args)`, each argument as `String.valueOf`, joined with ", " (as endpoints write theirs, but
  without an interface name). Names an app chooses can't collide with an endpoint's, which always has `Api.` in front.
- **Shared logic.** The due check (`never fetched`, `stale`, `has`) and the `stale-if-low` fallback move out of
  `Endpoints` into a package-private core class (`FetchLog`), which both use. `Endpoints` keeps its rules, policy and
  `refetch`/`savedOnly` scopes, then asks `FetchLog`.
- **Save and note.** Call outside any transaction; then save, then note the fetch. Without Spring there's no shared
  transaction, so a note that fails after a good save leaves the call due: the next read fetches again, which costs a
  call but loses nothing. (Endpoints keep their single transaction.)
- **Deprecation.** Each `spend` overload becomes one line calling the builder, `@Deprecated(forRemoval = true)`
  pointing to it; their tests stay green.

## Risks / Trade-offs

- **Two ways for a while** (`spend` and `call`): the docs show only `call`; `spend` disappears at 1.0.
- **Keys by hand**: an app that names the same call differently in two places gets two log rows, so it fetches twice.
  The docs show naming each call once, in the wrapper class.
- **`Steward.java` at its size limit**: only the two `call` methods go there; the deprecated `spend` bodies shrink to
  one line each, which frees room.
