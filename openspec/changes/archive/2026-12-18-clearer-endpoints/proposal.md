# Proposal

## Why

Steward 0.13 made "can I afford this?" one call, but using endpoints is still hard for someone new. Wiring four GOAL
endpoints in the betting app showed six snags: `fetched(...)` sounds like "set the time" but only fills a gap; there's
no plain way to say "fetch this if it's due"; page rules need a class and a record that copies the method's
parameters; optional work is refused after a restart (and in every test) until the API's count is heard; there are
several ways to spend with no guide in the code; and an endpoint can carry ten annotations. Before 1.0 is the time to
fix names that mislead.

## What Changes

- **One handle per call.** `endpoints.call(ScoresApi::fixtures, "PL")` returns a handle with `fetchIfDue()` (new),
  `read(reader)`, `readWithInfo(reader)`, `due()` (with why), `evict()` and `fetchedBefore(at)` (today's `fetched`,
  renamed). The old `read` / `readWithInfo` / `evict` / `fetched` overloads stay one version, deprecated.
- **Rules without mirror records.** A rule (`LastPage`, `ExpectedPages`, `Saver`) may take the call
  (`StewardEndpoints.Call`, `call.arg("league")`); records still work. Built-in `LastPage.WhenEmpty` and
  `LastPage.WhenShort` cover most paged APIs with no class.
- **`Steward.forTests(...)`**: a Steward that has heard the API's count, so optional work runs as in a running app.
- **`steward.spend(resource)`** replaces `steward.call(resource)` (deprecated one version), so "call" means an
  endpoint's call only. `Steward`'s Javadoc opens with a which-to-use table.
- **`@Stale(after = "7d", on = NewSeason.class)`** replaces `@StaleAfter` and `@StaleOn` (both deprecated one version).
- **Everything still works without Spring**, with Java's `HttpClient` and with a vendor SDK: the handle, rules,
  `forTests` and `spend` need no Spring class, and `NoSpringTest` covers them.
- Docs: optional work after a restart at the top of Priorities; `@AtMost` and `@Held` shown with actions
  only (`@StepByStep` works on endpoints too); README, CHANGELOG 0.14.0, docs site. `public-api.txt` updated.
- Apps follow: the betting app (`endpoints.read`, `fetched`, `@StaleAfter`/`@StaleOn`, its page rules) and Quartermaster
  (nothing it uses changes; its build checks it).

## Capabilities

### New Capabilities

None.

### Modified Capabilities

- `api-allowance`: reads, carry-over, pages, staleness and one-off calls get the names above; new handle, built-in page
  rules and `forTests`.

## Out of Scope

- Removing the deprecated names (0.15).
- New behaviour: what's due, what's counted and what's refused stay exactly as in 0.13.
- Automation in the betting app; the docs rewrite itself (the user is redoing the docs).

## Impact

Steward's public API (breaking, with deprecations), `public-api.txt`, README and CHANGELOG; the betting app's
`GoalEndpoints`, `OddsEndpoints`, `GoalStats`, `GoalSavers`, `FootballStatsController`, `StatsRefreshService` and tests.
