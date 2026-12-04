# Tasks

## 1. Re-checked when old

- [x] 1.1 `RecheckTest` (fixed clock, an allowance whose usage check is a counter): another app used some (decided on 450), headers keep it fresh (never asked), the check fails (own count, a warning), at most once per re-check time; red first
- [x] 1.2 `Allowance.recheckAfter()` (15 minutes, `Duration.ZERO` off) and `usageCost()` (0, spent per check) and the lazy re-check before `check`, `estimate` and `room`, outside the lock, one at a time; `RecheckTest` and `MemoryStoreTest` green

## 2. AllowanceInterceptor

- [x] 2.1 Rename `StewardGuardTest` to `AllowanceInterceptorTest`, plus one test that `StewardGuard` still checks and counts; red first
- [x] 2.2 `AllowanceInterceptor`; `StewardGuard extends AllowanceInterceptor`, deprecated for removal; tests green

## 3. A refused call answers 503

- [x] 3.1 `RefusedTest` (MockMvc, a controller whose call is refused at 23:00 UTC): 503, `Retry-After: 3600`, the reason as the Problem Detail's detail; an app's own handler wins; `getMessage()` is the plain reason; only web apps get it
- [x] 3.2 `RefusedAdvice` (auto-configured in web apps), `Refused.retryAfter()` (the reset, the API's Retry-After or the pace's wait); `RefusedTest`, `PaceTest`, `ActionsTest` green

## 4. Allowances in configuration

- [x] 4.1 `ConfiguredAllowancesTest` (`ApplicationContextRunner`): the yaml allowance, every option, declared twice stops the start; red first
- [x] 4.2 `steward.allowances.*` bound and added to the beans in `StewardAutoConfiguration`; test green

## 5. The most a run has cost

- [x] 5.1 `ActionsTest`: 129, 141, 126 under "refresh 120 s" give likely 132 and most 141; declared 120 for "refresh 60 s"; red first
- [x] 5.2 `Steward.most(action, units, settings)`; test green

## 6. The limit from what's used, the API's refusals, jumps

- [x] 6.1 Tests first: `withUsed` (19,500 left + 500 used = 20,000), `RefusedByApiTest` (429 without headers: empty until the reset; with a usage check: re-checked; never counted), the jump warning (fell 100 more than 1 call); red first
- [x] 6.2 `Headers.withUsed`, `Allowance.exhaustedWhen()` and the refusal handling in the interceptor, the jump check in `answered`; tests green

## 7. Release

- [x] 7.1 README: `AllowanceInterceptor` throughout (with the old name noted), re-checks in "When the count can drift", allowances in `application.yaml` in Configuration, the 503 in "When a call is refused", `most` in Learnt costs, `withUsed` and the API's refusals in How calls are counted, the configured limit as the fallback until the API says its own, Google Maps as an API that bills past its free amount (why Steward stops at 0); the docs site rebuilt
- [x] 7.2 Version 0.2.0 in `pom.xml`; `.\run test` green; `openspec validate --all --strict` clean

## 8. Code review

- [x] 8.1 One path to the usage check (start-up, refusals and re-checks through `Rechecks`: a start-up failure warns too); `RecheckTest`
- [x] 8.2 Every decision re-checks (call, estimate, room, affordable, plan), plain reads never; `RecheckTest`
- [x] 8.3 Bookkeeping helpers (`charge`, `leftOf`, `limitOf`); `available` no longer changes anything
- [x] 8.4 `Steward` under 600 lines: `Watching` (what's noticed, warnings) and `Learnt` (learnt costs) split out; `ClassSizeTest` keeps every class under 600
- [x] 8.5 A `Retry-After` may be an HTTP date; `RefusedByApiTest`
- [x] 8.6 Tests share one football fixture (`Fixtures`); comments brought up to date

## 9. Any Java app

- [ ] 9.1 Tests first: `NoSpringTest` (the core run in a class loader with no Spring or Micrometer jar: a SQLite `DataSource`, 3 calls spent, 997 left after a restart), `AllowanceHttpClientTest` (the JDK's own HTTP server as the API: 587 read from the headers, nothing sent when nothing's left, a used-up refusal), `StewardBoundaryTest` (core classes use no Spring; every Spring dependency optional); red first
- [ ] 9.2 Spring dependencies optional in `pom.xml`; `JdbcAllowanceStore` (plain JDBC, the same schema), used by the auto-configuration; `AllowanceRepository` deprecated for removal; `StewardTest`, `MemoryStoreTest`, `NoSpringTest` green
- [ ] 9.3 `Answers` (reading an answer, shared); `AllowanceHttpClient`; `AllowanceHttpClientTest`, `AllowanceInterceptorTest`, `RefusedByApiTest` green
- [ ] 9.4 README: "a lightweight Java library"; Install for any Java app; "Without Spring" (plain Java, Dropwizard) in place of "Without Spring Boot"; Java's `HttpClient` in Other clients; Steward's `CLAUDE.md` (plain JDBC); the docs site rebuilt; `.\run test` green; `openspec validate --all --strict` clean

## Workflow follow-up

- Archive this change, tag `v0.2.0` (the user pushes).
- Quartermaster and the betting app move to 0.2.0 in their own small changes (`AllowanceInterceptor`, refusals as `Steward.Refused`).
