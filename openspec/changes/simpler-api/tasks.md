## 1. Steward: one estimate

- [ ] 1.1 `Estimate` record (affordable, cost, upTo, likely, most, remaining, howMany, text, ask, why, choices, useItOrLoseIt, afterTheReset, optional) with `level(bands)`; `Estimate.Choice` (kind, units, cost, affordable, text, parts)
- [ ] 1.2 `plan.estimate()` returns it (from what `Total` and `Offer` computed); `steward.estimate(work)` and `steward.estimate(resource, cost)`
- [ ] 1.3 Remove `Plan.Total`, `Offer`, `plan.confirmation()`, `Steward.Estimate` (old), `Steward.Affordable`, `affordable(...)`, `level(...)` ×2, `likely(job)`, `most(job)`; Steward's own callers and tests follow, numbers unchanged
- [ ] 1.4 `EstimateTest`: the scenarios of "One estimate"

## 2. Steward: the web API and names

- [ ] 2.1 `StewardActions.estimate(...)` (was `confirmation`); `Part` / `Ask` on `StewardActions`; `Confirmation` removed
- [ ] 2.2 `StewardWebController`: `GET /actions/{action}/estimate`, `POST /estimate`; the OpenAPI descriptions
- [ ] 2.3 `@Importance` → `@Priority` (value by static import), `@UpTo` → `@AtMost`, `@Reserved` → `@Held`, `holds()` → `held()`; readers and messages
- [ ] 2.4 `PublicApiTest` with `src/test/resources/public-api.txt`
- [ ] 2.5 Version 0.13.0 in the POM and README install snippet

## 3. Apps

- [ ] 3.1 Quartermaster: `ui-popups.js`, `cost-badges.js`, `gallery.js` read `affordable` and call the estimate URLs; their tests; docs and specs naming the URLs
- [ ] 3.2 Betting app: `LiveCosts` (`estimate(...).likely()`), `StatsRefreshService`, action classes and endpoint interfaces (`@Priority`, `@AtMost`), pages' estimate URLs and tests, docs
- [ ] 3.3 Parent POM / apps on Steward 0.13.0; watcher build green; JS tests green

## 4. Docs

- [ ] 4.1 README: the estimate section (one call, its fields), the annotation tables, the web API table; no `confirmation(`, `affordable(`, `@Importance`, `@UpTo`, `@Reserved` left
- [ ] 4.2 CHANGELOG 0.13.0: every removal and rename with its replacement
- [ ] 4.3 Docs site rebuilt
