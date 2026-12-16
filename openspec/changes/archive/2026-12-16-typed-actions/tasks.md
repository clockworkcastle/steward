## 1. Actions as classes

- [x] 1.1 `TypedActionsTest`: a costed class run, priced and confirmed; its kebab name; a free class published counts nothing; old `Action.of` still works
- [x] 1.2 `StewardAction`; a class turned into an `Action` (`@StewardApi`, `@Cost`, `@Importance`, `@StepByStep`); `run(StewardAction, …)`; `publish`

## 2. Stale on an action

- [x] 2.1 `StaleOnTest`: one league, both teams (a list), no fields, with `@StaleAfter`, over a restart (JDBC store), now (fetched, and left for later), wrong fields fail at start, a Spring event
- [x] 2.2 `@StaleOn(value, now)`; matching worked out and checked at start; rows in the fetch log; `state` reading them; `now` through a plan
- [x] 2.3 The Spring listener

## 3. Chained costs

- [x] 3.1 `ChainedCostsTest`: a free action's cost, a costed one plus what it sets off, its confirmation
- [x] 3.2 `Plan.add(action)` adding what it sets off (one step: a fetch never sets off another)

## 4. Calls lists and the web API

- [x] 4.1 `DescribeTest`: label, why, group, names from `CallNames`, the reasons, pages
- [x] 4.2 `@Describe`, `CallNames`, `EndpointCalls.calls()` using them
- [x] 4.3 Web API: action classes by kebab name, fields from query parameters (`StewardWebControllerTest`); `Actions` taking classes; scanning the app's packages in Spring Boot

## 5. Docs and wrap-up

- [x] 5.1 README: Usage → Actions (declaring, `run`, `publish`, estimates with what they set off); When It's Due (`@StaleOn`, `now`, matching); the annotation tables (`@StaleOn`, `@Describe`); Web API (action classes); Troubleshooting (the start-up errors); How It Works
- [x] 5.2 CHANGELOG (the reasons are in this change's design: Steward keeps no decisions file); `openspec validate --all --strict`; `.\run test` green; site rebuilt
