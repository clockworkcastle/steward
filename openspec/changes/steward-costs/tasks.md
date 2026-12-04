## 1. Steward

- [ ] 1.1 `Cost` (base, per unit, range: least / likely / most), `Action` (name, cost, mode: all-or-nothing / step-by-step), declared on an `Allowance`
- [ ] 1.2 `steward.estimate(api, action, units)`; `spend(api, action, run, cost, call)`; the step-by-step stop at the reserve
- [ ] 1.3 `steward_spend` in `steward/schema.sql`: each spend (api, action, run, settings, amount, at); averages per action and settings (last 10 runs), drift warning
- [ ] 1.4 `Plan`: items added up, fits / to spare, the reset; `steward.plan(...)`, `steward.actions(api)`
- [ ] 1.5 Tests (each scenario below), `StewardBoundaryTest` still green; README; archive

## 2. Quartermaster and the betting app (in their repos)

- [ ] 2.1 Quartermaster: `GET /api/allowances` lists actions; `POST /api/allowances/plan`
- [ ] 2.2 Betting app: declares its actions; the Settings page and the pop-ups read Steward's cost lines instead of working them out
