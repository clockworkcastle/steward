## 1. Priorities and the guard (first: they give Steward its purpose and its numbers)

- [x] 1.1 `Priority` (essential, normal, background) and per-allowance thresholds; `spend`/`check` take a priority
- [x] 1.2 `affordable(api, cost, priority)`, with the "use it or lose it" hint near the reset
- [x] 1.3 `Headers` (X_RATELIMIT, IETF, named) on `Allowance`; `guard(api, priority)`: a RestClient interceptor
- [x] 1.4 Real costs (cost header, else left before less after); mismatch warnings; "left" from the API or our count
- [x] 1.5 Rate limits: a 429 spends nothing; a warning for headers that look per-minute; the IETF's structured headers

## 2. Actions and plans

- [x] 2.0 Kept in the database or in memory (`steward.store`); caught up after a restart from the API's count or its usage check

- [x] 2.1 `Cost` (base, per unit), `Action` (name, cost, mode, priority, "up to"); `estimate(action, units, settings)`
- [x] 2.2 `steward_run` (api, action, settings, cost, at); `run(...)`; averages of the last 10 per action and settings
- [x] 2.2b A warning when an action's learnt cost is far from its declared one
- [x] 2.3 `Plan`: items added up, fits / to spare / short, after the reset
- [x] 2.4 Micrometer: left, spent, available per priority, refusals, warnings per API (for Grafana); `/actuator/steward`

## 3. Finish (each group: tests first, green, commit)

- [x] 3.1 README, spec, archive
- [x] 3.2 Also done here: memory or database, pacing, what counts, `@Spends`, `room`, `OPTIONAL` (was background)

## 4. In their repos (tracked there)

- [ ] 4.1 Quartermaster: `GET /api/allowances` shows actions, warnings, how sure; a plan endpoint
- [ ] 4.2 Betting app: guards on The Odds API's and GOAL API's clients, priorities (bet-window odds essential,
      Refresh Matches background...), its actions; the Settings page and pop-ups read Steward's cost lines
