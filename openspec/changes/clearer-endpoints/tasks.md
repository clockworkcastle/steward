# Tasks

## 1. One handle per call

- [ ] 1.1 `CallHandleTest` (fetch if due, why it's due, read/readWithInfo/evict/fetchedBefore through the handle)
- [ ] 1.2 `EndpointCall` and `endpoints.call(...)` for `M1`–`M4` and written calls; old `read`/`readWithInfo`/`evict`/`fetched` deprecated, delegating
- [ ] 1.3 `StaleOnTest`'s carry-over through `fetchedBefore`

## 2. Rules given the call, built-in page rules

- [ ] 2.1 `PageRulesTest` (a rule reading `call.arg("league")`; `WhenEmpty`; `WhenShort` with `@Pages(size = 100)`)
- [ ] 2.2 `EndpointRules.args` passes `Call` when a rule takes it; `Call.text`/`number`
- [ ] 2.3 `LastPage.WhenEmpty`, `LastPage.WhenShort`, `@Pages(size)` with its start-up check

## 3. `@Stale`

- [ ] 3.1 `EndpointsTest`/`StaleOnTest` scenarios on `@Stale(after, on, now)`; old and new together stops the start
- [ ] 3.2 `@Stale`; `@StaleAfter`/`@StaleOn` deprecated, read as `@Stale`

## 4. Spending and tests

- [ ] 4.1 `HandCallsTest` on `steward.spend(...)`; `ForTestsTest`
- [ ] 4.2 `steward.spend` (builder renamed `Spend`), `steward.call` deprecated; `Steward.forTests(...)`
- [ ] 4.3 `Steward`'s Javadoc opens with the which-to-use table

## 5. Without Spring

- [ ] 5.1 `NoSpringTest`: a vendor SDK interface with `@Stale`, the handle, `spend`, `forTests`, a rule given the call
- [ ] 5.2 Green with no Spring jar

## 6. Apps

- [ ] 6.1 Betting app: `endpoints.call(...)` for its reads and carry-overs, `@Stale`, `GoalStats.HistoryDone`/`ResultsDone` and pages rules given the call (records dropped), `Steward.forTests` in tests in place of `said(...)` where it was only for this
- [ ] 6.2 Quartermaster builds unchanged; no deprecation warnings left in either app

## 7. Docs and release notes

- [ ] 7.1 `public-api.txt`, `NamesTest`; README (new names only; optional work after a restart at the top of Priorities; `@AtMost`/`@Held`/`@StepByStep` with actions only); CHANGELOG 0.14.0 with a before/after table
- [ ] 7.2 Docs site rebuilt; full build and JS tests green
