## 1. Tests first

- [x] 1.1 Move every test off the old forms (24 `spend`, 10 `plan("…")`, `room`, `total`, `now`, `left()`, `times()`, `Headers.left`, `left-header`, `steward.left`, `StewardGuard`, `AllowanceRepository`, `Breakdown`) to the current ones, same numbers; delete the tests that only checked an old name still works
- [x] 1.2 `StewardBoundaryTest`: drop `StewardGuard.java` from `SPRING_ONLY`

## 2. Remove

- [x] 2.1 `StewardGuard`, `AllowanceRepository`, `Breakdown` (and the endpoint's `Breakdown` lookup)
- [x] 2.2 The "left" names: `Now`, `now(…)`, every `left()`, `Headers.left`, `left-header` (`AllowanceProperties`, `ConfiguredAllowance`), the `steward.left` gauge
- [x] 2.3 The `(action, units, settings)` forms, `Room`, `Level.times()`, `plan(resource)`, `Plan.add(action, units…)`, `afterTheReset(action, units, settings)`, `total()` / `Total`, `Plan.offer()`, `Action.cost()`
- [x] 2.4 `Steward.spend(...)`; the `annotated-calls` change drops its "spend forms until 1.0" requirement
- [x] 2.5 `.\run test` green (Steward, Quartermaster, the betting app)

## 3. Docs

- [x] 3.1 README: no old names left; CHANGELOG 0.12: each removal and its replacement
- [x] 3.2 Site rebuilt
