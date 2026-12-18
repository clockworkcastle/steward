# Design

## Context

`StewardEndpoints` has about 30 public methods: `read`, `readWithInfo`, `evict` and `fetched`, each once per number of
parameters (method references `M1`–`M4`), plus `calls(...)` and the written-call forms (`Class<A>, Consumer<A>`).
Rules are classes named in annotations (`@Pages(until = ...)`), so they can't be lambdas; Steward fills their argument
record from the call's values by component name (`EndpointRules.args`). `StewardEndpoints.Call(endpoint, args)` with
`arg(name)` already exists. Optional work is refused while an API is in `Steward.unsure` (nothing heard since the
start). The betting app uses `endpoints.read` 10 times, `fetched` twice, `@StaleAfter` 6 times, `@StaleOn` 7 times,
and two `LastPage` and two `ExpectedPages` classes; Quartermaster uses none of these.

## Goals / Non-Goals

**Goals:** each name says what it does; the common paged API needs no class of its own; tests behave like a running
app; plain Java and vendor SDKs keep every feature they have now.

**Non-Goals:** changing what's due, counted or refused; removing the deprecated names (0.15).

## Decisions

- **`endpoints.call(m, values...)` returns `EndpointCall`.** One overload per arity (`M1`–`M4`) and one written-call
  form; every per-call verb lives on the handle, so the arity overloads aren't multiplied by verbs. It's a small final
  class over (endpoint, values); it holds no state, so making one per use is cheap. Alternative: a fluent
  `endpoints.on(m).with(...)`: rejected as two steps for one thing.
- **`fetchIfDue()` returns `boolean`** (fetched or not), not the response: reads stay with `read(reader)`, so the data
  always comes from where the app keeps it.
- **`fetchedBefore`** names what it does (an earlier fetch that Steward didn't see). Alternative `carryOver`: less plain.
- **Rules given the call:** when a rule's argument type is `Call`, `EndpointRules.args` passes the `Call`; records keep
  their start-up check of component names. `Call.arg` stays untyped (`Object`), plus `text(name)` and `number(name)`.
- **Built-in page rules** need the items: the response if it's a `Collection`, else its first `Collection` field or
  record component, else (a `Map`) its first list value. `@Pages(size)` (default 0, needed only by `WhenShort`, checked
  at start-up).
- **`@Stale(after, on, now)`** in one annotation; the old two still read, and a method carrying old and new together
  stops the start (no silent precedence).
- **`steward.spend(resource)`**: "call" is kept for an endpoint's call. `spend` returns today's `CallBuilder`, renamed
  `Spend`.
- **`Steward.forTests(allowances[, remaining])`**: a static factory over `MemoryAllowanceStore` that marks each API as
  heard. It is ordinary public API, not test-scoped, so plain-Java and Spring tests use the same thing.
- **Endpoints need no Spring jar.** The save-and-log step took Spring's `TransactionOperations`; it now takes a plain
  `Consumer<Runnable>` (Spring Boot passes a `TransactionTemplate`, plain Java runs it as it is), so a vendor SDK's
  interface works with only Steward on the class path (`NoSpringTest`).
- **Deprecated for one version**, each with `@Deprecated(since = "0.14", forRemoval = true)` and Javadoc naming the
  new form. `PublicApiTest` lists both until 0.15.

## Risks / Trade-offs

- **Two names for a while** → both documented in the CHANGELOG with a before/after table; the README shows only the
  new ones.
- **Item finding for `WhenEmpty`/`WhenShort` guesses wrong on odd responses** → the rule says at start-up which field it
  uses when it can tell from the type, and apps can still write their own.
- **Breaking before 1.0** → apps in this workspace move in the same change; nobody else uses Steward yet.
