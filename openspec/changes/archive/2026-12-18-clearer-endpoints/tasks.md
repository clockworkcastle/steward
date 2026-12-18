# Tasks

## 1. One handle per call

- [x] 1.1 `CallHandleTest` (fetch if due, why it's due, read/readWithInfo/evict/fetchedBefore through the handle)
- [x] 1.2 `EndpointCall` and `endpoints.call(...)` for `M1`–`M4` and written calls; old `read`/`readWithInfo`/`evict`/`fetched` deprecated, delegating
- [x] 1.3 `StaleOnTest`'s carry-over through `fetchedBefore`

## 2. Rules given the call, built-in page rules

- [x] 2.1 `PageRulesTest` (a rule reading `call.arg("league")`; `WhenEmpty`; `WhenShort` with `@Pages(size = 100)`)
- [x] 2.2 `EndpointRules.args` passes `Call` when a rule takes it; `Call.text`/`number`
- [x] 2.3 `LastPage.WhenEmpty`, `LastPage.WhenShort`, `@Pages(size)` with its start-up check

## 3. `@Stale`

- [x] 3.1 `EndpointsTest`/`StaleOnTest` scenarios on `@Stale(after, on, now)`; old and new together stops the start
- [x] 3.2 `@Stale`; `@StaleAfter`/`@StaleOn` deprecated, read as `@Stale`

## 4. Spending and tests

- [x] 4.1 `HandCallsTest` on `steward.spend(...)`; `ForTestsTest`
- [x] 4.2 `steward.spend` (builder renamed `Spend`), `steward.call` deprecated; `Steward.forTests(...)`
- [x] 4.3 `Steward`'s Javadoc opens with the which-to-use table

## 5. Without Spring

- [x] 5.1 `NoSpringTest`: a vendor SDK interface with `@Stale`, the handle, `spend`, `forTests`, a rule given the call
- [x] 5.2 Green with no Spring jar (endpoints no longer need `spring-tx`: the transaction step is a plain hook)

## 6. Apps

- [x] 6.1 Betting app: `endpoints.call(...)` for its reads and carry-overs, `@Stale`, `GoalStats.HistoryDone`/`ResultsDone` and pages rules given the call (records dropped), `Steward.forTests` in tests in place of `said(...)` where it was only for this
- [x] 6.2 Quartermaster builds unchanged; no deprecation warnings left in either app

## 7. Docs and release notes

- [x] 7.1 `public-api.txt`, `NamesTest`; README (new names only; optional work after a restart at the top of Priorities; `@AtMost`/`@Held` with actions only; `@StepByStep` works on both, so it stays in both); CHANGELOG 0.14.0 with a before/after table
- [x] 7.2 Docs site rebuilt; full build and JS tests green
