# Tasks

## 1. Jobs in Steward

- [x] 1.1 `JobsTest`: times, every/over (count 60, rounded down, at least 1), once, refusals, the key ("every 120 s"), plans of one and several jobs, two allowances refused, confirmation
- [x] 1.2 `Job` record, `Action.Every`, sealed `Work` (Action and Job), `Action.times/every`
- [x] 1.3 `run`, `level`, `Plan.add` and `Plan.afterTheReset` take `Work`; learnt costs keyed by the job
- [x] 1.3b `steward.plan()` (allowance from the jobs), `Plan.estimate()` (same `Plan.Total`, one job reads as `estimate` did), `Plan.confirmation()` (same `Offer`)
- [x] 1.3c `Plan.Total` gains `remaining` and `howMany` ("fits 8 times"); `Level.howMany()` (`times()` deprecated); `JobsTest` "how many more fit", "doesn't fit"
- [x] 1.4 Old `(action, units, settings)` forms of `estimate`/`offer`/`room`/`run`/`level`, `Room`, `Level.times()`, `plan(resource)`, `Plan.add(action, units[, settings])`, `afterTheReset(action, units, settings)`, `total()` and `Plan.offer()` deprecated, one line each, calling the new ones; `JobsTest` "same answer"
- [x] 1.5 Keep `Steward.java` ≤ 600 lines (`ClassSizeTest`); move code out rather than raise the limit
- [x] 1.6 `ActionsTest`, `OfferTest` and the rest keep the old forms (their coverage until 1.0); `JobsTest` covers jobs and plans; `LevelsTest` reads `howMany()`

## 2. Docs

- [x] 2.1 README: Actions gets a Jobs section ("the action is what one costs; the job is how many"): times, every/over, and how settings map to the count or another action; Options table updated (A to Z)
- [x] 2.2 README: every example uses jobs, `count` and `seconds` (comments say what's counted), general values; Estimates and Confirmation show the plan (`add`/`afterTheReset`/`estimate`/`confirmation`); their Arguments tables become the plan's
- [x] 2.2b README: Estimates becomes **Plans** (what a plan is; `add`, `afterTheReset`, `estimate()`; How Many More Fit; Arguments and Fields). Confirmation stays its own page: a short plan read with `confirmation()`, linking to Plans, then the choices, nothing held, when to ask. Links to Estimates move to Plans; Usage stays A to Z
- [x] 2.3 CHANGELOG 0.9.0 (learnt costs under old text keys aren't reused by jobs; Steward keeps its decisions in the changelog and this change); version 0.9.0
- [x] 2.4 Steward green (watcher), tag `v0.9.0` locally

## 3. Quartermaster and the betting app

- [x] 3.1 Quartermaster on Steward 0.9.0; its `Offers`/`OfferAnswer` and docs use jobs; tests green
- [x] 3.2 Betting app (the stats refresh runs `action.times(units)`; the live refresh stays on the deprecated form, its learnt costs kept, until Steward learns per one: `docs/ideas.md`). Planned: `LiveRefresher`, `OddsCacheService`, `StatsRefreshService` and the rest pass jobs (`every(...).over(...)` for live refreshes); `BettingActionsTest` updated; README/decisions note the learnt costs restart once
- [x] 3.3 `.\run test` green across all three; commit each repo locally (push by the user)

## 4. Site

- [x] 4.1 Rebuild the docs site from the README; check the Actions and Estimates pages
