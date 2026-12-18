## Context

Today a plan reads two ways: `plan.estimate()` gives a `Plan.Total` (cost, available, fits, howMany, text...) and
`plan.confirmation()` gives an `Offer` (ask, why, choices). Beside them, `Steward` has `estimate(resource, cost)` (its
own `Estimate` record), `affordable(...)` (`Affordable`), `level(...)` (`Level`), and `likely(job)` / `most(job)`.
The web API answers `Confirmation` (the `Offer` with string kinds, parts by name, and `usage`). The numbers all come
from the same places (`Estimates`, `Learnt`, `Offer.of`); only the answers differ.

## Goals / Non-Goals

**Goals:** one answer type for "can I afford this?"; one entry point for any work; the web API in the same words as
Java; annotation names that match their idea; the public surface listed in a test.

**Non-Goals:** any change to the numbers (costs, learning, checks, choices, words); merging the ways to spend; the docs
rework.

## Decisions

1. **`Estimate` is one record**, made by `Plan`: `affordable`, `cost`, `upTo`, `likely`, `most`, `remaining`,
   `howMany`, `text`, `ask`, `why`, `choices`, `useItOrLoseIt`, `afterTheReset`, `optional`, plus what `level(bands)`
   needs (the run's cost, the period's limit, what's available). `level(bands)` is a method, since only the app knows
   its bands. `steward.estimate(work)` is `steward.plan().add(work).estimate()`; `estimate(resource, cost)` plans a
   one-off cost as today. *Instead of* keeping `Total` and `Offer` and adding a wrapper: two records for one answer is
   the problem being fixed.
2. **`affordable`, not `fits`, is the field name** (Java and JSON). The words stay ("fits 70 times", "· fits ·"): they
   read well, and the pages show them unchanged.
3. **`likely` and `most` move onto the estimate.** For a plan they're the sums over its parts; for one action, the
   same numbers `steward.likely(job)` / `most(job)` gave. The betting app's `LiveCosts` reads
   `steward.estimate(new LiveRefresh(on).times(1, settings)).likely()`.
4. **The web API: `estimate` everywhere.** `GET {base}/actions/{action}/estimate` and `POST {base}/estimate` replace
   the `confirmation` URLs, with no old aliases: the only clients are the two apps, changed in the same release.
   `StewardActions.confirmation(...)` → `estimate(...)`; `Confirmation.Part` / `Ask` → `StewardActions.Part` / `Ask`.
   The JSON gains nothing else: a choice is `{kind, units, cost, affordable, text, parts}`.
5. **`@Priority(OPTIONAL)`** lives in `steward.endpoint` beside the other annotations; its value is the
   `steward.Priority` enum, read by static import (`import static io.github.clockworkcastle.steward.Priority.OPTIONAL`)
   because both types are named `Priority`. Messages say `@Priority`. `@AtMost` and `@Held` are plain renames;
   `ActionInfo.holds()` → `held()`.
6. **`PublicApiTest`** reads Steward's compiled classes by reflection (public types in its packages, their public
   methods and constructors) and compares with `src/test/resources/public-api.txt`. A failure prints the lines to
   add or remove, so updating the list is a deliberate edit.
7. **Version 0.13.0.** 0.12.0 is published; the CHANGELOG lists each removal with what replaces it.

## Risks / Trade-offs

- [Pages calling the old URLs break] → both apps move in the same change; Quartermaster's kit tests and the betting
  app's page tests cover every estimate URL they call.
- [`@Priority` needs a static import] → the README and the error messages show the import; an app that prefers can
  write the enum in full.
- [`Estimate` is a large record] → it's the one answer; its Javadoc groups the fields (the answer, the numbers, the
  pop-up, the hints).

## Migration Plan

Steward first (with its tests unchanged in their numbers), then Quartermaster's kit, then the betting app, built
together by the watcher. CHANGELOG 0.13.0 maps every old name to its new one. Rollback: revert the three repos'
commits together.

## Open Questions

(none)
