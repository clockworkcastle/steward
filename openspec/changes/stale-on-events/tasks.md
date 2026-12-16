## 1. Stale on events

- [ ] 1.1 `StaleOnTest`: one league, by team, no fields, both with `@StaleAfter`, kept over a restart (JDBC store), wrong fields fail at start
- [ ] 1.2 `@StaleOn`; field matching worked out and checked at start; `endpoints.happened(event)` writing event rows; `state` reading them
- [ ] 1.3 Spring: a listener for published events (test in `StaleOnTest`)

## 2. Calls lists in the app's words

- [ ] 2.1 `DescribeTest`: label, why, group, names from `CallNames`, the reasons ("fetched 2 hours ago", "waiting for GameFinished", "GameFinished since it was fetched"), pages
- [ ] 2.2 `@Describe`, `CallNames` (a bean in Spring Boot), `EndpointCalls.calls()` using them

## 3. Docs and wrap-up

- [ ] 3.1 README: When It's Due covers `@StaleOn` (Code | Annotations) and raising events (plain and Spring); the annotations tables gain `@StaleOn` and `@Describe`; How It Works mentions events
- [ ] 3.2 CHANGELOG; `openspec validate --all --strict`; `.\run test` green; site rebuilt
