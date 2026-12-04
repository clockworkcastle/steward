# Tasks

## 1. Re-checked when old

- [ ] 1.1 `RecheckTest` (fixed clock, an allowance whose usage check is a counter): another app used some (decided on 450), headers keep it fresh (never asked), the check fails (own count, a warning), at most once per re-check time; red first
- [ ] 1.2 `Allowance.recheckAfter()` (15 minutes, `Duration.ZERO` off) and `usageCost()` (0, spent per check) and the lazy re-check before `check`, `estimate` and `room`, outside the lock, one at a time; `RecheckTest` and `MemoryStoreTest` green

## 2. AllowanceInterceptor

- [ ] 2.1 Rename `StewardGuardTest` to `AllowanceInterceptorTest`, plus one test that `StewardGuard` still checks and counts; red first
- [ ] 2.2 `AllowanceInterceptor`; `StewardGuard extends AllowanceInterceptor`, deprecated for removal; tests green

## 3. A refused call answers 503

- [ ] 3.1 `RefusedTest` (MockMvc, a controller whose call is refused at 23:00 UTC): 503 and `Retry-After: 3600` with no app code; the reason as the Problem Detail's detail with `spring.mvc.problemdetails.enabled`; `getMessage()` is the plain reason; red first
- [ ] 3.2 `Refused extends ErrorResponseException`, with the pace's wait for `Retry-After` when too fast; `RefusedTest`, `PaceTest`, `ActionsTest` green

## 4. Allowances in configuration

- [ ] 4.1 `ConfiguredAllowancesTest` (`ApplicationContextRunner`): the yaml allowance, every option, declared twice stops the start; red first
- [ ] 4.2 `steward.allowances.*` bound and added to the beans in `StewardAutoConfiguration`; test green

## 5. The most a run has cost

- [ ] 5.1 `ActionsTest`: 129, 141, 126 under "refresh 120 s" give likely 132 and most 141; declared 120 for "refresh 60 s"; red first
- [ ] 5.2 `Steward.most(action, units, settings)`; test green

## 6. The limit from what's used, the API's refusals, jumps

- [ ] 6.1 Tests first: `withUsed` (19,500 left + 500 used = 20,000), `RefusedByApiTest` (429 without headers: empty until the reset; with a usage check: re-checked; never counted), the jump warning (fell 100 more than 1 call); red first
- [ ] 6.2 `Headers.withUsed`, `Allowance.exhaustedWhen()` and the refusal handling in the interceptor, the jump check in `answered`; tests green

## 7. Release

- [ ] 7.1 README: `AllowanceInterceptor` throughout (with the old name noted), re-checks in "When the count can drift", allowances in `application.yaml` in Configuration, the 503 in "When a call is refused", `most` in Learnt costs, `withUsed` and the API's refusals in How calls are counted, the configured limit as the fallback until the API says its own, Google Maps as an API that bills past its free amount (why Steward stops at 0); the docs site rebuilt
- [ ] 7.2 Version 0.2.0 in `pom.xml`; `.\run test` green; `openspec validate --all --strict` clean

## Workflow follow-up

- Archive this change, tag `v0.2.0` (the user pushes).
- Quartermaster and the betting app move to 0.2.0 in their own small changes (`AllowanceInterceptor`, refusals as `Steward.Refused`).
