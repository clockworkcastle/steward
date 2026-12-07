# Tasks

## 1. Balance

- [x] 1.1 `BalanceTest`: `balance("scores-api")` (952 remaining, 48 spent, 902 available, no call); `balances()` in declared order; `now(...)` unchanged
- [x] 1.2 `Steward.Balance`, `balance`, `balances`; `now`/`all`/`Now` deprecated

## 2. Remaining in the records, headers and configuration

- [x] 2.1 Tests: `Share`, `Usage`, `Estimate`, `Count` and `Headers` read by `remaining()`, `left()` still answering; `remaining-header: x-calls-remaining` → 412 remaining; `left-header` still read; both set stops the start
- [x] 2.2 Rename the components, add the deprecated `left()` methods, `Headers.remaining(...)`, `remaining-header`

## 3. Text and metrics

- [x] 3.1 Tests' expected lines to "remaining" ("12 calls · 488 remaining", "5 credits needed, 3 remaining until it resets", "about 8 more (81 calls each, 707 remaining)", offers, plans, Stopped lines); `MetricsTest`: `steward.remaining` (and `steward.left`)
- [x] 3.2 `Estimates`, `Offer`, `Plan`, refusals, `ConfiguredAllowance` messages; `StewardMetrics` both gauges

## 4. Quartermaster and the app

- [x] 4.1 Quartermaster: `AllowancesController` and `OfferAnswer` on `Balance`; its JavaScript reads `remaining`; its tests and spec lines; pom on 0.8.0
- [x] 4.2 The betting app: `balance(...)`/`.remaining()` in `GoalApiClient`, `OddsCredits`, `LiveRefresher`, `OddsCacheService`; tests that check printed lines

## 5. Docs and release

- [x] 5.1 README: Allowance Status → Balance (`balance`, `remaining`); "left" → "remaining" throughout; `remaining-header`; CHANGELOG 0.8.0 (what's renamed, what's deprecated)
- [x] 5.2 Pom 0.8.0; `.\run test` green (Steward, Quartermaster, the app); main spec's scenarios reworded; archive; tag `v0.8.0` (the user pushes); site and `llms.txt` rebuilt
