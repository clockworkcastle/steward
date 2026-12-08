# Design

## Context

Endpoints (`Endpoint`, `Endpoints`, `EndpointCalls`) need Spring's jars: they read annotations and SpEL. Their fetch
log (`AllowanceStore.readFetch/writeFetch`), checks, counting and plans are plain Java. `Plan` runs `EndpointCalls`
directly. `Steward.java` is at 596 of its 600 lines. The core must work with no Spring jar (`NoSpringTest`).

## Goals / Non-Goals

**Goals:** a call defined by hand has everything an interface method has, used the same ways (call, read, plans);
one-off calls; the `spend` forms deprecated.

**Non-Goals:** moving endpoints onto the same engine (they keep theirs; a later change, once both are proven); learning
a cost from numbers an SDK hides.

## Decisions

- **One argument, typed by `fetch`.** `steward.call(resource, name)` returns a builder; `.fetch(Function<A, R>)` (or
  `.fetchPage(BiFunction<A, Integer, R>)` for pages) fixes the argument and response types, so the later options are
  typed: `.saveWith(BiConsumer<A, R>)`, `.has(Predicate<A>)`, `.cost(ToLongFunction<A>)`, `.pages(atMost, Predicate<R> last)`,
  `.forEach(Supplier<Collection<A>>)`. A call whose request has several values takes a record as its argument, or
  reads the rest (markets, regions) from the app's settings inside `fetch`, as `@With` does.
  *Alternative:* an `Object...` argument list like endpoints' (untyped, and lambdas would need casts).
- **Immutable, defined once.** Each option returns a new builder (like `Action`); the finished one is kept in a field
  or a bean and used anywhere. Its name plus argument is the fetch-log key: `fixtures(PL)`.
- **Plans.** A package-private interface (`FetchWork`: `due()`, `fetch(arg)`, `stepByStep`, `after`) that both
  `EndpointCalls` and the hand calls implement, so `Plan.due()`/`run()` take either; `Plan` stops naming
  `EndpointCalls`. Estimates and breakdowns come through `Calls`, as now.
- **Shared, not merged.** The due check and `stale-if-low` fallback (`FetchLog`, core) and the page loop are used by
  both; endpoints keep their rules, policy and scopes on top.
- **One-off calls** (`steward.call(resource)` with no name): `.cost`, `.importance`, `.costAtMost` and `run(call)` /
  `run(call, costFrom)` only; options that need a name (`staleAfter`, `saveWith`, `forEach`…) aren't on its type.
- **Rules by name.** A `stale-after` rule takes `path` or `call`; `call` matches a hand call's name (and only hand calls,
  so an endpoint's rules stay path-based). `StalenessPolicy` gets the call's name and argument for hand calls.
- **Scopes and warnings.** `Endpoints.refetch`/`savedOnly` are `ScopedValue`s; they move to a core holder so hand calls
  can see them (the public methods stay on `Endpoints`, delegating). The too-often warning moves to `Watching`.
- **`countFrom`.** A function from the response to the API's remaining count (and optionally its cost), fed to
  `steward.said(...)` and the cost learning, as headers are.
- **No double count.** A hand call run inside the guard (`AllowanceHttpClient`, `AllowanceInterceptor`) sets a scoped
  flag; the builder then checks but leaves the counting to the guard, which reads the headers.
- **Save and note** happen after the call, outside any transaction (none without Spring): a note that fails after a
  good save leaves the call due, which costs a call but loses nothing.
- **Deprecation**: each `spend` becomes one line calling the one-off builder, `@Deprecated(forRemoval = true)`.

## Risks / Trade-offs

- **Two engines for a while** (endpoints' and hand calls'): shared pieces keep them in step; merging is a later change.
- **Names by hand**: the same call named twice gets two log rows. The docs define each call once, in one place.
- **Size**: the builder and its plan work are new classes; `Steward` gains only `call(...)`.
