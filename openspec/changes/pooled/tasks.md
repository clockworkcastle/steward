## 1. Room

- [ ] 1.1 Move `estimate`, `room`, `affordable`, `usage` out of `Steward` into a helper it delegates to; all existing tests pass unchanged

## 2. Modes and who

- [ ] 2.1 `Allowance.Mode`, `mode()`, `PerUser`, `perUser()`; `AllowanceProperties` / `ConfiguredAllowance` (`mode`, `per-user-limit`, `per-user-period`); startup error for a per-user limit on an individual allowance
- [ ] 2.2 `Steward.as(user, work)`, `Steward.user()`; `Now.mode`
- [ ] 2.3 `StewardUserFilter` (Spring-only, off by default, `steward.pooled.user-from-principal`); `StewardBoundaryTest` list

## 3. Shares

- [ ] 3.1 `Shares`, `AllowanceStore.readShare` / `writeShare` (default in memory), `JdbcAllowanceStore`, `steward_share` in `schema.sql`
- [ ] 3.2 Hooks: spending inside `as` counts to the share; `available` = min(share left, pool available − holds); refusal names the share
- [ ] 3.3 `steward.now(resource, user)` with `Share`
- [ ] 3.4 `PooledTest`: shared work, the share runs out, the pool runs out first (offer What Fits for 6), a new day resets the share, two concurrent calls with one left

## 4. Reservations

- [ ] 4.1 `Action.reserved()`, `Holds`, `run` holds and releases
- [ ] 4.2 `HoldsTest`: two games, credits for one; released at the end; a hold doesn't outlive a failed run

## 5. Release

- [ ] 5.1 README "Pooled allowances" (when it's worth it; pass an id, not personal data), CHANGELOG 0.5.0 (Now's new component), spec "Checked by" lines
- [ ] 5.2 pom 0.5.0, Quartermaster's migration adds `steward_share` (its `StewardTableTest`), `.\run test` green, `openspec validate pooled --strict`, tag `v0.5.0` (the user pushes)
