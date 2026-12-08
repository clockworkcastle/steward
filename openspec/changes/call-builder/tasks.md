# Tasks

## 1. One-off calls

- [x] 1.1 `HandCallsTest`: plain; a call that throws spends nothing; a cost from the response (checked at the most, 0 for empty); importance refused under the floor
- [x] 1.2 `steward.call(resource)`: `cost`, `importance`, `costAtMost`, `run(call)`, `run(call, costFrom)`

## 2. Calls defined by hand

- [x] 2.1 `HandCallsTest`: called directly (sent, counted, saved, noted); importance; a cost from its argument
- [x] 2.2 `steward.call(resource, name)`, `fetch`/`fetchPage`, `cost`, `importance`, `staleAfter`, `saveWith`, `has`; `.call(arg)`
- [x] 2.3 `FetchLog` (core): the due check and `stale-if-low`, shared with `Endpoints` (`EndpointsTest` stays green)

## 3. Reads

- [x] 3.1 `HandCallsTest`: not stale; stale; `has` false; low; a failed save
- [x] 3.2 `.read(arg, reader)`, `.readWithInfo(arg, reader)`, `.evict(arg)`

## 4. Pages and plans

- [x] 4.1 `HandCallsTest`: two pages (estimate "up to 5", run spends 2); due ones; values not known yet with `after`; step by step
- [x] 4.2 `.pages`, `.forEach`, `.upTo`, `.after`, `.stepByStep`; `.calls()` as plan work with `forEach(items)` and `times(n)`
- [x] 4.3 `FetchWork` shared by `EndpointCalls` and hand calls; `Plan.due()`/`run()` take either

## 5. The rest endpoints have

- [x] 5.1 `HandCallsTest`: overridden by a `call:` rule; `StalenessPolicy`; `refetch` and `savedOnly`; called again and again
- [x] 5.2 `stale-after` rules by `call`; the policy, scopes and warning shared with hand calls
- [x] 5.3 `HandCallsTest`: `.countFrom` (count follows, cost learnt, warned); through a wrapped `HttpClient`, counted once
- [x] 5.4 `.countFrom`; the guard counts a hand call made through it, the builder doesn't

## 6. The old forms, and checks

- [x] 6.1 The three `spend` forms call the builder, deprecated; one scenario in `HandCallsTest`; old tests green
- [x] 6.2 `NoSpringTest` covers a hand call's read and plan with no Spring jar; `ClassSizeTest` green

## 7. Docs and release

- [ ] 7.1 README: the Vendor SDK and Java's HttpClient tabs define their calls with the builder, its methods listed under the example; the only difference noted: cost learning needs an SDK that shows the API's numbers (`.countFrom`)
- [ ] 7.2 CHANGELOG (0.12); site rebuilt; `.\run test` green
