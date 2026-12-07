# Tasks

## 1. Jobs in Steward

- [ ] 1.1 `JobsTest`: times, every/over (count 60, rounded down, at least 1), once, refusals, the key ("every 120 s")
- [ ] 1.2 `Job` record, `Action.Every`, sealed `Work` (Action and Job), `Action.times/every`
- [ ] 1.3 `estimate`, `room`, `offer`, `run`, `level` and `Plan.add` take `Work`; learnt costs keyed by the job
- [ ] 1.3b `Plan.estimate()` (same `Plan.Total`), `Plan.afterTheReset(job)`; `JobsTest` "a plan"
- [ ] 1.4 Old `(action, units, settings)` forms , `Plan.add(action, units[, settings])`, `afterTheReset(action, units, settings)` and `total()` deprecated, one line each, calling the new ones; `JobsTest` "same answer"
- [ ] 1.5 Keep `Steward.java` ≤ 600 lines (`ClassSizeTest`); move code out rather than raise the limit
- [ ] 1.6 Existing tests that use the old forms move to jobs (keep one deprecated-form test per method)

## 2. Docs

- [ ] 2.1 README: Actions gets a Jobs section ("the action is what one costs; the job is how many"): times, every/over, and how settings map to the count or another action; Options table updated (A to Z)
- [ ] 2.2 README: every example uses jobs, `count` and `seconds` (comments say what's counted), general values; Estimates' Arguments table becomes one argument (the job)
- [ ] 2.3 CHANGELOG 0.9.0 (learnt costs under old text keys aren't reused by jobs); decision in `docs/decisions.md`; version 0.9.0
- [ ] 2.4 Steward green (watcher), tag `v0.9.0` locally

## 3. Quartermaster and the betting app

- [ ] 3.1 Quartermaster on Steward 0.9.0; its `Offers`/`OfferAnswer` and docs use jobs; tests green
- [ ] 3.2 Betting app: `LiveRefresher`, `OddsCacheService`, `StatsRefreshService` and the rest pass jobs (`every(...).over(...)` for live refreshes); `BettingActionsTest` updated; README/decisions note the learnt costs restart once
- [ ] 3.3 `.\run test` green across all three; commit each repo locally (push by the user)

## 4. Site

- [ ] 4.1 Rebuild the docs site from the README; check the Actions and Estimates pages
