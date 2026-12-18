## 1. Steward: one estimate

- [x] 1.1 `Estimate` record (affordable, cost, upTo, likely, most, remaining, howMany, text, ask, why, choices, useItOrLoseIt, afterTheReset, optional) with `level(bands)`; `Estimate.Choice` (kind, units, cost, affordable, text, parts)
- [x] 1.2 `plan.estimate()` returns it (from what `Total` and `Offer` computed, both now package-private); `steward.estimate(work)` and `steward.estimate(resource, cost)` (a plan of one, so its line now ends "· fits N times" like any one job's)
- [x] 1.3 Remove `Plan.Total`, `Offer`, `plan.confirmation()`, `Steward.Estimate` (old), `Steward.Affordable`, `affordable(...)`, `level(...)` ×2, `likely(job)`, `most(job)`; Steward's own callers and tests follow, numbers unchanged
- [x] 1.4 `EstimateTest`: the scenarios of "One estimate"

## 2. Steward: the web API and names

- [x] 2.1 `StewardActions.estimate(...)` (was `confirmation`); `Ask` on `StewardActions`; `Confirmation` removed. Deviation: `Part` is `Estimate.Part` (a choice's parts use it, so it lives with the choice)
- [x] 2.2 `StewardWebController`: `GET /actions/{action}/estimate`, `POST /estimate`; the OpenAPI descriptions
- [x] 2.3 `@Importance` → `@Priority` (value by static import), `@UpTo` → `@AtMost`, `@Reserved` → `@Held`, `holds()` → `held()`; readers and messages
- [x] 2.4 `PublicApiTest` with `src/test/resources/public-api.txt`
- [x] 2.5 Version 0.13.0 in the POM and README install snippet

## 3. Apps

- [x] 3.1 Quartermaster: `ui-popups.js`, `cost-badges.js`, `gallery.js` read `affordable` and call the estimate URLs; their tests; docs and specs naming the URLs
- [x] 3.2 Betting app: `LiveCosts` (`estimate(...).likely()`), `StatsRefreshService`, action classes and endpoint interfaces (`@Priority`, `@AtMost`), pages' estimate URLs and tests, docs
- [x] 3.3 Parent POM / apps on Steward 0.13.0; watcher build green; JS tests green

## 4. Docs

- [x] 4.1 README: the estimate section (one call, its fields), the annotation tables, the web API table; no `confirmation(`, `affordable(`, `@Importance`, `@UpTo`, `@Reserved` left
- [x] 4.2 CHANGELOG 0.13.0: every removal and rename with its replacement
- [x] 4.3 Docs site rebuilt

## 5. Found while building

- [x] 5.1 The betting app's own `StatsRefreshService.Estimate` and Steward's `Estimate` shared one schema name in the API description; the app's is now `RefreshEstimate` (`SchemaNamesTest`)
- [x] 5.2 A regression test still read `function numberFirst` out of `steward-costs.js` after it moved to the kit (`UI.numberFirst`); it now tests the page's `costLine` as loaded
