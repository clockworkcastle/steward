## Why

Steward has grown many ways to ask one question, "can I afford this?": `steward.estimate(resource, cost)`,
`steward.affordable(...)`, `steward.level(...)` (two forms), `steward.likely(job)` / `most(job)`, `plan.estimate()`
(a `Plan.Total`), `plan.confirmation()` (an `Offer`) and, for the web, `StewardActions.confirmation(...)` (a
`Confirmation`). Each answers part of it with its own record, so a newcomer can't tell which to call. Some names also
don't match their idea: `@Importance` holds a `Priority`, `@UpTo` says what `atMost` and "(max)" say elsewhere, and
`@Reserved` is read back as `holds()`.

The apps barely use these from Java (the betting app calls only `likely(job)` and `available(...)`); their pages use
the web API. So one answer can replace them now at little cost to the apps. 0.12.0 is published, so this is 0.13.0,
breaking, before 1.0.

## What Changes

- **BREAKING One estimate.** `steward.estimate(work)` (any work: an action, `action.times(n)`,
  `action.every(..).over(..)`, a calls list), `steward.estimate(resource, cost)` and `plan.estimate()` all return one
  `Estimate`: `affordable()` (it fits now at its priority), `cost()`, `upTo()`, `likely()`, `most()`, `remaining()`,
  `howMany()` (how many more fit), `text()`, `ask()` / `why()` / `choices()` (for a pop-up), `useItOrLoseIt()`,
  `afterTheReset()`, `optional()`, and `level(bands)` (Low / Medium / High / No Usage).
- **BREAKING Removed, replaced by `Estimate`:** `Steward.Estimate` (old shape), `Steward.Affordable` and
  `steward.affordable(...)`, `Plan.Total`, `Offer` and `plan.confirmation()`, `steward.level(work, bands)` and
  `steward.level(resource, each, bands)`, `steward.likely(job)` and `steward.most(job)`.
- **BREAKING `fits` becomes `affordable`**, in `Estimate` and each choice, in Java and in the web API's JSON.
- **BREAKING The web API says estimate too:** `GET {base}/actions/{action}/estimate` and `POST {base}/estimate`
  (were `.../confirmation`), answering the same `Estimate` shape as Java (with `usage`). `StewardActions`' methods
  follow (`estimate(...)`, was `confirmation(...)`); `Confirmation` goes, its `Part` and `Ask` move to
  `StewardActions`. `price`, `calls`, `level` and the balances are unchanged.
- **BREAKING Renamed annotations:** `@Importance(Priority.OPTIONAL)` → `@Priority(OPTIONAL)` (the level by static
  import: the enum is also `Priority`); `@UpTo` → `@AtMost`; `@Reserved` → `@Held` (read back as `held()`, was
  `holds()`).
- **Kept as they are:** `check(...)` (the hard gate), `available(...)`, `balance(...)` and `all()` (plain reads),
  `usage(resource, spent)`, every way to spend, `StewardActions`' name.
- **A public-API test** lists Steward's public types and methods, so anything new that becomes public is added on purpose.
- **The apps follow:** Quartermaster's kit (the offer pop-up, cost badges and the gallery read `affordable`; the
  confirmation URLs become estimate URLs); the betting app (`LiveCosts`, `StatsRefreshService`, its pages' estimate
  URLs, its action classes' `@Priority` / `@AtMost`). README, CHANGELOG, docs site.

## Capabilities

### New Capabilities

(none)

### Modified Capabilities

- `api-allowance`: one `Estimate` answers whether work is affordable, what it costs, how many fit, its usage level
  and the pop-up's choices, in Java and the web API; the priority, "at most" and held annotations are renamed.

## Impact

- Steward's public API (0.13.0): `Steward` (`estimate`, removed `affordable`, `level`, `likely`, `most`), `Plan`,
  `Offer` and `Confirmation` (removed), new `Estimate`, `StewardActions`, `StewardWebController`, the annotations
  `@Importance` / `@UpTo` / `@Reserved` (renamed), and their readers (`TypedActions`, `Endpoint`, `EndpointCalls`).
- Steward's tests: renamed calls; numbers unchanged.
- Quartermaster: `ui-popups.js`, `cost-badges.js`, `gallery.js`, their tests; its docs and specs naming the URLs.
- The betting app: two Java call sites, its action classes and endpoint interfaces' annotations, its pages' estimate
  URLs and tests, docs.

## Out of scope

- Changing how costs are worked out, learnt or checked: every number stays the same.
- Merging the ways to spend (`call(...)`, `run(...)`, `@Spends` on a method, the interceptor, endpoints): they stay;
  the docs will say which to pick.
- The docs rework (a pick-your-path page, a glossary): separate.
