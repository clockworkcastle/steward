# Design

## Context

`Endpoints` reads seven annotation values as SpEL (`ForEach.values/atMost`, `With.value`, `Pages.until`,
`SaveWith.value/has`, `Cost.value`, `CountFrom.value`), evaluated against the app's beans with the call's arguments as
`#name`. The only user is the betting app (7 `@ForEach`, 8 `@SaveWith`, 5 `@Cost`, 2 `@Pages`); tests and the README
use them too. Action classes exist (`TypedActions`) but only for one run, a fixed `@Cost`, and no calls list.

## Goals / Non-Goals

**Goals:** every rule that runs app code is a class the compiler checks; costs readable at a glance; action classes
able to replace every `Action.of`; endpoints no longer need a Spring expression library.

**Non-Goals:** typing `after` (a sibling method's name, checked at start-up); removing `Action.of`; `@Describe`.

## Decisions

**The small interfaces** (package `endpoint`): in Spring Boot each is the app's bean of that type, else one built with its
dependencies; without it, registered with `endpoints.use(instance)`, else made with its no-argument constructor:

| Rule | Annotation | Interface |
|---|---|---|
| A call per value | `@ForEach(Competitions.class)` | `Values`: `Collection<?> values()`, `default OptionalLong atMost()` |
| One value for every call | `@With(param = "markets", value = TickedMarkets.class)` | `Value`: `Object value()` |
| Last page | `@Pages(param = "page", atMost = 5, until = ResultsDone.class)` | `LastPage<R, A>`: `boolean last(R response, A args)` |
| Saving (no class of the app's) | `@SaveWith(FixtureSaver.class)` | `Saver<R, A>`: `void save(R response, A args)`, `default boolean has(A args)` |
| Count shown in the answer | `@CountFrom(UsageShown.class)` | `Remaining<R>`: `long remaining(R response)` |

`A` is a record the app names, filled from the call's parameters by name (the rule `@StaleOn` and `@ForEach` items
already use); `Void` when unneeded. Start-up checks each record field names a parameter. Alternative considered: a
`Map<String, Object>` of arguments: rejected, it's strings again.

**`@ForEach` fills by name.** A record's fields fill the parameters of the same names; a plain value fills `param`, which
may be left out when exactly one parameter isn't filled otherwise. `atMost` moves onto `Values` (a method, not text).

**Saving from the app's class.** `Endpoints.save(Runnable)` called inside the app's implementation registers the save
for the call in progress (thread-bound); Steward runs it with the fetch-log row in one transaction after the method
returns, so the guarantee is `@SaveWith`'s: a failing save logs nothing and the call stays due. Called outside a
Steward call, it just runs. Alternative: let the app save itself and log separately: rejected, a crash between them
leaves saved-but-due or logged-but-unsaved.

**Costs.** `@Cost(long)` on a method, an interface (every method) or an action class. `@CostEach` on a parameter or
record field multiplies by its items: a collection's size, an array's length, a comma-separated text's parts, a
number's value. Several `@CostEach` multiply. An action class may instead implement `long cost()` (from `StewardAction`,
default: its `@Cost`, else 0), for costs like "2 a game, 3 with commentary".

**Action classes like `Action.of`.** `Actions` and the web API accept `units` for a class too (that many runs, as
today); `Calls.of(Class<? extends StewardAction>, supplier)` gives a class a calls list; priority from `@Importance`,
"up to" from `@UpTo` (the `.ranged()` of `Action.of`).

**SpEL removed**, not deprecated: endpoints are 0.12-only and 0.12 isn't released.

## Risks / Trade-offs

- More small classes in apps: one per list of values, saver or last-page check. The price of the compiler checking
  them; a class may still serve several endpoints when they take the same values.
- `Endpoints.save` is thread-bound: a save from another thread isn't seen. Documented; start-up can't check it.
- `Endpoints` stays under 600 lines: the rule classes are found and called by its own class (`EndpointRules`).
