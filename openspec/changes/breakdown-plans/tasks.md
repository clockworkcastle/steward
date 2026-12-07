# Tasks

## 1. Steward

- [ ] 1.1 `CallsTest`: due calls in a plan, `all()`, a job with `all()`, nothing due, a run, a confirmation, a `Breakdown` still working
- [ ] 1.2 `Calls` (non-sealed, extends `Work`; `job()` = due calls); `Breakdown` deprecated, extending it; the endpoint finds either
- [ ] 1.3 `Plan` keeps what it's given and adds up when read; `all()`; lists read once per `add`
- [ ] 1.4 `BreakdownTest` becomes `CallsTest` where it tests the list itself; spec "Checked by:" lines follow
- [ ] 1.5 README: Actions' Jobs leads with the three ways (calls, `times`, `every`/`over`); What Work Calls becomes Calls (in a plan, `all()`); Plans' Arguments and Fields; CHANGELOG 0.10.0; version 0.10.0

## 2. Quartermaster and the betting app

- [ ] 2.1 Quartermaster on 0.10.0: its `Breakdowns` service and docs use `Calls` (the endpoint names stay)
- [ ] 2.2 The betting app declares `Calls`; the settings page's costs (`/stats/estimate` fresh parts, Refresh Odds) come from plans of its declared calls with `all()`, after checking the page saves a change before asking; a test for each
- [ ] 2.3 `.\run test` green across all three; commit each repo locally

## 3. Site

- [ ] 3.1 Rebuild the docs site; archive the change; tag `v0.10.0` (the user pushes)
