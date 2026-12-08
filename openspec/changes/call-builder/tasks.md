# Tasks

## 1. The builder

- [ ] 1.1 `CallBuilderTest`: a plain call; its own importance (refused under the floor); a cost from its arguments; a cost from the response (checked at the most, counted at 0 for empty); a call that throws spends nothing
- [ ] 1.2 `CallBuilder` (core, immutable): `cost`, `atMost`, `importance`, `run(call)`, `run(call, costFrom)`; `steward.call(resource)`

## 2. Stale-after without an interface

- [ ] 2.1 `CallBuilderTest`: not stale (read, no call, nothing counted); stale (called, saved, logged); `has` false; low (`stale-if-low`); a failed save leaves it due
- [ ] 2.2 `FetchLog` (core): the due check and `stale-if-low`, moved from `Endpoints`, which now uses it (`EndpointsTest` stays green)
- [ ] 2.3 `steward.call(resource, name, args...)`, `staleAfter`, `has`, `fetch(call, save).read(reader)`

## 3. The old forms

- [ ] 3.1 The three `spend` overloads call the builder, `@Deprecated(forRemoval = true)`; their existing tests stay green; one scenario in `CallBuilderTest`
- [ ] 3.2 `NoSpringTest` covers the builder (a named, stale-after read with no Spring jar); `ClassSizeTest` green

## 4. Docs and release

- [ ] 4.1 README: Vendor SDK and Java's HttpClient tabs use `steward.call`, its methods listed under the example; "When It Needs Care" dropped; `spend` named only as deprecated
- [ ] 4.2 `docs/ideas.md`: `.forEach` for plans of named calls; CHANGELOG; site rebuilt; `.\run test` green
