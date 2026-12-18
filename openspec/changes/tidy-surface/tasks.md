# Tasks

## 1. Hooks out of Steward

- [ ] 1.1 `HooksTest` (said through hooks; Steward has no `said`/`spent`/`check`… in `public-api.txt`)
- [ ] 1.2 `Hooks` and `steward.hooks()`; adapters, endpoints and metrics use it; Steward's own tests follow

## 2. One meaning for "call"

- [ ] 2.1 Tests on `Args` (`PageRulesTest`), `Calls.Entry`, `Calls.Line`
- [ ] 2.2 Renames in Steward

## 3. Pricing by name

- [ ] 3.1 `ActionsByNameTest`/`StewardWebControllerTest` on `estimate(Ask)` and `estimate(List<Ask>)`
- [ ] 3.2 `StewardActions` down to `estimate(Ask)`, `estimate(List<Ask>)`, `price`, `action`, `calls`, `all`; `Ask` builder

## 4. Due calls as handles

- [ ] 4.1 `CallHandleTest`: `calls(m).due()` handles and `args()`
- [ ] 4.2 `EndpointCalls` with a private `FetchWork`

## 5. Answers without public constructors

- [ ] 5.1 A test that each answer's JSON keeps its fields (`AnswersJsonTest`)
- [ ] 5.2 `Estimate`, `Calls.Answer`, `Calls.Line` as final classes; JSON records in the web controller and Actuator

## 6. `@RunsAt`

- [ ] 6.1 Tests on `@RunsAt`
- [ ] 6.2 `@RunsAt` in place of the `@Priority` annotation; messages say `@RunsAt`

## 7. Stores

- [ ] 7.1 `KeyValueStoreTest` (count and fetch log survive a new Steward over the same map); the warning
- [ ] 7.2 `KeyValueStore`, `AllowanceStore.of(...)`, the start-up warning

## 8. 0.14's deprecated names removed

- [ ] 8.1 Removed; `DeprecatedNamesTest` deleted

## 9. Apps, docs

- [ ] 9.1 Betting app and Quartermaster on 0.15; full build and JS tests green
- [ ] 9.2 `public-api.txt`; README; CHANGELOG 0.15.0 with a before/after table; docs site
