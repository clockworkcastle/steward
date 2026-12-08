# Tasks

## 1. One-off calls

- [ ] 1.1 `HandCallsTest`: plain; a call that throws spends nothing; a cost from the response (checked at the most, 0 for empty); importance refused under the floor
- [ ] 1.2 `steward.call(resource)`: `cost`, `importance`, `costAtMost`, `run(call)`, `run(call, costFrom)`

## 2. Calls defined by hand

- [ ] 2.1 `HandCallsTest`: called directly (sent, counted, saved, noted); importance; a cost from its argument
- [ ] 2.2 `steward.call(resource, name)`, `fetch`/`fetchPage`, `cost`, `importance`, `staleAfter`, `saveWith`, `has`; `.call(arg)`
- [ ] 2.3 `FetchLog` (core): the due check and `stale-if-low`, shared with `Endpoints` (`EndpointsTest` stays green)

## 3. Reads

- [ ] 3.1 `HandCallsTest`: not stale; stale; `has` false; low; a failed save
- [ ] 3.2 `.read(arg, reader)`, `.readWithInfo(arg, reader)`, `.evict(arg)`

## 4. Pages and plans

- [ ] 4.1 `HandCallsTest`: two pages (estimate "up to 5", run spends 2); due ones; values not known yet with `after`; step by step
- [ ] 4.2 `.pages`, `.forEach`, `.upTo`, `.after`, `.stepByStep`; `.calls()` as plan work with `forEach(items)` and `times(n)`
- [ ] 4.3 `FetchWork` shared by `EndpointCalls` and hand calls; `Plan.due()`/`run()` take either

## 5. The old forms, and checks

- [ ] 5.1 The three `spend` forms call the builder, deprecated; one scenario in `HandCallsTest`; old tests green
- [ ] 5.2 `NoSpringTest` covers a hand call's read and plan with no Spring jar; `ClassSizeTest` green

## 6. Docs and release

- [ ] 6.1 README: the Vendor SDK and Java's HttpClient tabs define their calls with the builder, its methods listed under the example; "what doesn't carry over" cut to what still can't
- [ ] 6.2 CHANGELOG (0.12); site rebuilt; `.\run test` green
