# Tasks

## 1. Steward

- [x] 1.1 `CallsTest`: due calls in a plan, `all()`, a job with `all()`, nothing due, a run, a confirmation, a `Breakdown` still working
- [x] 1.2 `Calls` (non-sealed, extends `Work`; `job()` = due calls); `Breakdown` deprecated, extending it; the endpoint finds either
- [x] 1.3 `Plan` keeps what it's given and adds up when read; `all()`; lists read once per `add`
- [x] 1.4 `BreakdownTest` becomes `CallsTest` where it tests the list itself; spec "Checked by:" lines follow
- [x] 1.5 README: Actions' Jobs leads with the three ways (calls, `times`, `every`/`over`); What Work Calls becomes Calls (in a plan, `all()`); Plans' Arguments and Fields; CHANGELOG 0.10.0; version 0.10.0

## 2. Quartermaster and the betting app

- [x] 2.1 Quartermaster on 0.10.0: its `Breakdowns` service and docs use `Calls` (the endpoint names stay)
- [x] 2.2 The betting app declares `Calls` (its settings page keeps its own fresh counts for now: before fixtures are saved it counts every club's squad, which a list of calls can't say yet; noted in `docs/ideas.md`). Planned: the settings page's costs (`/stats/estimate` fresh parts, Refresh Odds) come from plans of its declared calls with `all()`, after checking the page saves a change before asking; a test for each
- [x] 2.3 `.\run test` green across all three; commit each repo locally

## 3. Site

- [ ] 3.1 Rebuild the docs site; archive the change; tag `v0.10.0` (the user pushes)
