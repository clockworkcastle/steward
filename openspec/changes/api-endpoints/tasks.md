# Tasks

## 1. Endpoints and values

- [x] 1.1 `EndpointsTest`: registered and by-hand endpoints, a group with no allowance left alone, `@ForEach` and `@With` values (read each time), start-up checks (bad SpEL, bad `after`, overloads)
- [x] 1.2 Find the registered HTTP service groups and add Steward's interceptor to each group named like an allowance (Spring's group configurer); `endpoints.register(...)` for interfaces built by hand
- [x] 1.3 `@ForEach`, `@With`, `@Cost`, `@StepByStep` annotations; SpEL with the app's beans and the call's arguments, parsed at start-up
- [x] 1.4 `endpoints.calls(ScoresApi::fixtures)`: a serializable method reference read as Spring Data's `TypedPropertyPath` does
- [x] 1.5 Costs: `@Cost`, else learnt per method from the headers, else 1; the disagreement warning

## 2. Fetch log and savers

- [x] 2.1 `FetchLogTest`: fresh and stale by rule, no rule always due, `has`, no key logged, saved with the fetch, a failed save, a direct call saved
- [x] 2.2 `steward_fetch` (JDBC, created with Steward's tables) and the memory map; `stale-after` rules by `PathPattern` in `AllowanceProperties`
- [x] 2.3 `@SaveWith` (repository type or bean method) and `has`; the HTTP call outside any transaction, then save + log in one (`TransactionTemplate`)
- [x] 2.4 `@StaleAfter` on the method (a duration or `forever`; the allowance's `fetch` rule overrides it; a bad value stops the start); `EndpointsTest`: own freshness, a rule overriding it, a bad value
- [x] 2.5 `@At` becomes `@Importance`; without it, a call runs at its caller's priority (`Steward.at`), not always NORMAL; `EndpointsTest`: an OPTIONAL caller refused under the floor

## 3. Not known yet and pages

- [x] 3.1 Tests: `atMost` ("up to 92"), `after` order in a run, `@Pages` loop and learnt page counts
- [x] 3.2 `atMost`, `after`, `@Pages` (with `pages` in the fetch log)

## 4. Reads

- [x] 4.1 `ReadsTest`: not due, due, low (`stale-if-low`), refused, `refetch`, `savedOnly`, `evict`, a read's own freshness, `StalenessPolicy`
- [x] 4.2 `read`, `readWithInfo` (`value`, `age`, `fetched`, `stale`), `Endpoints.refetch`, `Endpoints.savedOnly`, `evict`, `StalenessPolicy`

## 5. Plans from endpoints

- [x] 5.1 `EndpointPlansTest`: due ones, `all()`, `breakdown()` states, `due()`, `forEach(param, items).times(n)`, `run()` (only due, `after` order, all-or-nothing, `@StepByStep`)
- [x] 5.2 An endpoint's calls as plan work; `Plan.due()` and `Plan.run()`
- [x] 5.3 The two warnings: calls outside the interface, a not-due endpoint called directly 10+ times
- [x] 5.4 `ClassSizeTest` green: endpoints in their own classes (`Endpoints`, `FetchLog`, `Reads`), one-line methods on `Steward`

## 6. Docs and release

- [x] 6.1 README: an Endpoints section (the interface, `@ForEach`/`@With`/`@Cost`/`@Pages`, `stale-after`, `@SaveWith`, `read`, overrides, plans with `due()`/`run()`); the data kept three ways (table rows with Spring Data JDBC, an in-memory cache with Spring's Cache, anything else); the pairing rule; the Example uses it
- [ ] 6.2 CHANGELOG; version; site rebuilt; `.\run test` green; archive; tag (the user pushes)

## 7. The betting app (one part at a time)

- [x] 7.1 Fixtures: `ScoresApi.fixtures` with `@ForEach` and `@SaveWith` into its existing table; the refresh and settings page from a plan; its own fixtures due checks removed (moved to the betting app's `steward-endpoints` change)
- [x] 7.2 Squads (`atMost`, `after`, `@StepByStep`) and results (`@Pages`) (moved to the betting app's `steward-endpoints` change)
- [x] 7.3 Odds: match result, extra markets (`@With`, `@Cost` from markets × regions), bet windows (`forEach(games).times(windows)`, essential) (moved to the betting app's `steward-endpoints` change)
- [x] 7.4 Remove the app's `Calls` lists and fresh-count code that the endpoints replace; `.\run test` green (moved to the betting app's `steward-endpoints` change)
