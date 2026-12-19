# Design

## Context

Measured on 0.14's `public-api.txt`: `Steward` 34 methods, of which apps' main code calls `at`, `available`, `balance`,
`publish` and `run`, and tests call `said`; adapters (`AllowanceInterceptor`, `AllowanceHttpClient`, endpoints) call
`check`, `pace`, `spent`, `answered`, `refusedByApi`, `rateLimited`. `StewardActions`' estimate overloads are used only
by Steward's own web controller. `EndpointCalls.fetch`/`dueArgs` are public because it implements the internal
`FetchWork`. `AllowanceStore` has 4 abstract and 9 default methods; the defaults keep nothing, so a store of one's own
that doesn't override `readFetch` makes every endpoint call always due. No Jackson dependency in Steward: its web
controller returns records, which Spring's Jackson serialises by accessor.

## Goals / Non-Goals

**Goals:** each public name means one thing; `Steward` shows only what an app does; nothing public that no app
calls; a store of your own in three methods.

**Non-Goals:** behaviour changes; deprecation shims for 0.15's renames.

## Decisions

- **`Hooks` is a plain final class** returned by `steward.hooks()` (naming rule: handed back, so a plain name). It
  delegates to the same synchronized internals; no new state. `StewardMetrics` reads `hooks().refusals(...)`.
- **`Args`** stays nested (`StewardEndpoints.Args`), so it can't clash with another library's `Args`; imported as
  `StewardEndpoints.Args`. Same fields as today's `Call` plus `text` and `number`.
- **`Calls.Entry` and `Calls.Line` stay two types:** an entry is what the app lists (no order, cost optional); a line is
  Steward's answer (its place among the due ones, the cost worked out). One type would need fields that are empty on
  one side.
- **`Ask` as a record with a builder-style copy:** `Ask.of("squads").units(12).fields(Map.of("markets", "btts"))`.
  Its JSON (POST `/estimate`) stays `{"action": …, "units": …, "calls": …}` plus the two new optional fields.
- **`EndpointCalls` holds a private `FetchWork`** instead of implementing it, so its plumbing leaves the public API.
  `due()` builds handles from the due arguments; `EndpointCall.args()` gives an `Args`.
- **Answers as final classes:** constructors package-private, accessors unchanged (`affordable()`…). The web
  controller and Actuator endpoint answer with records nested inside them, with the same simple names (`Estimate`,
  `Answer`, `Line`) and the same components, so the JSON, the apps' pages and the OpenAPI schema names don't change.
  Alternative, Jackson annotations: rejected, as Steward has no Jackson dependency.
- **`@RunsAt`** in `endpoint`, value of the enum `Priority`; `@Priority` the annotation is deleted.
- **`AllowanceStore.KeyValue`** (nested: "KeyValueStore" clashes with Kafka Streams and others): `String get(String key)`, `void put(String key, String value)`, `void remove(String key)`.
  `AllowanceStore.of(kv)` writes each row as one text value under a key (`steward/<api>/row`, `…/fetch/<call>`,
  `…/runs/<action>/<settings>` holding the last 10, `…/periods` the last 31), so Redis, a file or a map works.
  `keepsAcrossRestarts()` is true (the app chose a store it keeps).
- **The warning**: at `register`, if the store's class doesn't override `readFetch` (and isn't Steward's own), log
  once: "<store> keeps no fetch log: every call of <api>'s endpoints is always due".

## Risks / Trade-offs

- **Everything breaks again for the apps** → they move in the same change; CHANGELOG has a before/after table.
- **JSON records mirroring the answers can drift** → a test compares each answer class's accessors with its JSON
  record's components.
- **Key-value encoding is Steward's own format** → versioned with a `v1|` prefix so it can change later.
