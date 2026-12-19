# Tasks

## 1. Hooks out of Steward

- [x] 1.1 `HooksTest` (said through hooks; Steward has no `said`/`spent`/`check`… in `public-api.txt`)
- [x] 1.2 `Hooks` and `steward.hooks()`; adapters, endpoints and metrics use it; Steward's own tests follow

## 2. One meaning for "call"

- [x] 2.1 Tests on `Args` (`PageRulesTest`), `Calls.Entry`, `Calls.Line`
- [x] 2.2 Renames in Steward

## 3. Pricing by name

- [x] 3.1 `ActionsByNameTest`/`StewardWebControllerTest` on `estimate(Ask)` and `estimate(List<Ask>)`
- [x] 3.2 `StewardActions` down to `estimate(Ask)`, `estimate(List<Ask>)`, `price`, `action`, `calls`, `all`; `Ask` builder

## 4. Due calls as handles

- [x] 4.1 `CallHandleTest`: `calls(m).due()` handles and `args()`
- [x] 4.2 `EndpointCalls` without `FetchWork` (Plan uses it directly); handles keep the values written into a call; `EndpointCall.fetch()` for whatever its age (the betting app's refresh needs it)

## 5. Answers without public constructors

- [x] 5.1 A test that each answer's JSON keeps its fields (`AnswersJsonTest`)
- [x] 5.2 `Estimate`, `Calls.Answer`, `Calls.Line` as final classes; JSON records in the web controller and Actuator

## 6. `@RunsAt`

- [x] 6.1 Tests on `@RunsAt`
- [x] 6.2 `@RunsAt` in place of the `@Priority` annotation; messages say `@RunsAt`

## 7. Stores

- [x] 7.1 `KeyValueStoreTest` (count and fetch log survive a new Steward over the same map); the warning
- [x] 7.2 `AllowanceStore.KeyValue` (nested: `KeyValueStore` clashes with Kafka Streams), `AllowanceStore.of(...)`, the start-up warning

## 8. 0.14's deprecated names removed

- [x] 8.1 Removed; `DeprecatedNamesTest` deleted

## 9. Apps, docs

- [x] 9.1 Betting app and Quartermaster on 0.15; full build and JS tests green
- [x] 9.2 `public-api.txt`; README; CHANGELOG 0.15.0 with a before/after table; docs site
