## 1. Room

- [ ] 1.1 Move `answered` into `Answers`; `Steward` delegates; all tests pass unchanged

## 2. Usage level

- [ ] 2.1 `Level`, `Level.Bands`, `Levels.level`; `steward.level(resource, each, bands)` and `level(action, units, settings, bands)`; per-user limit inside `as`
- [ ] 2.2 `LevelsTest`: High (500 a month, 23 each, 60/25 → 21, HIGH), Low (1,000 a day, 96 each, 10/5 → 10, LOW), free run LOW, bands checked

## 3. Forecast

- [ ] 3.1 `Forecast`, `steward.forecast(resource)`, the warning in `now().warnings()`
- [ ] 3.2 `ForecastTest`: heading for empty (600 by the 10th → around the 17th), lasting (200 by the 10th: none), too early (day 2: none), a daily allowance's time of day

## 4. History

- [ ] 4.1 `History` (refused units, first run-out time), `AllowanceStore.PeriodRow`, `recordPeriod` / `recentPeriods`, memory and JDBC, `steward_period` (last 31 kept)
- [ ] 4.2 The keeps-running-out warning and its number; `HistoryTest`: four of seven days → "about 1,400 calls a day"; two of seven: none; kept across a restart (JDBC)

## 5. Release

- [ ] 5.1 README "Usage level" and the two warnings, CHANGELOG 0.6.0, spec "Checked by" lines
- [ ] 5.2 pom 0.6.0; Quartermaster's migration for `steward_period` and Clear Data; `.\run test` green; archive; tag `v0.6.0` (the user pushes)
