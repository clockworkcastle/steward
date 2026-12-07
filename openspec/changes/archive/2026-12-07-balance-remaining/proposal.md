# Proposal

## Why

The docs' page for reading an allowance's numbers had no good name ("Allowance Tracking", "Allowance Status"),
because the call is `steward.now(...)`, which says when, not what. And "left" reads poorly next to the APIs' own word,
"remaining" (`X-RateLimit-Remaining`). Code and docs should use the same words.

## What Changes

- **`steward.balance(resource)`** returns a **`Steward.Balance`**: what's spent and remaining, the reserve, what's
  available, when it starts again, whether the number is the API's, its warnings. `steward.balances()` gives every
  allowance's. The docs page is called **Balance**.
- **"remaining" everywhere "left" was:**
  - Record components: `Balance.remaining()`, `Share.remaining()`, `Usage.remaining()`, `Estimate.remaining()`,
    `Allowance.Count(remaining, limit, resetsAt)`, `Headers.remaining` (and `Headers.remaining("x-calls-remaining")`).
  - Configuration: `steward.allowances.<name>.remaining-header`.
  - Metrics: the gauge `steward.remaining`.
  - Printed text: "12 calls · 488 remaining", "5 calls needed, 3 remaining until it resets", "about 8 more (81 calls
    each, 707 remaining)", and the same in offers, plans and refusals.
  - JSON (Actuator, and Quartermaster's `/api/allowances`): `remaining`, not `left`.
- **The old names keep working until 1.0, marked deprecated:** `now()`, `all()`, `Steward.Now` (unchanged), each
  record's `left()` (returning `remaining()`), `Headers.left(...)`, `left-header`, and the `steward.left` gauge
  (published beside `steward.remaining`). JSON and printed text change at once.
- Quartermaster and the betting app move to `balance()` and `remaining`.

Released as Steward 0.8.0.

## Out of Scope

- `steward.balance(allowanceBean)` (an overload taking the allowance itself): an idea for later.
- Renaming other words (spent, available, reserve) or any behaviour: only names change.
- Removing the old names: at 1.0.

## Capabilities

### New Capabilities

(none)

### Modified Capabilities

- `api-allowance`: a new requirement, "Balance, in remaining": the read call and the word used everywhere; the
  existing scenarios' printed lines change from "left" to "remaining" (see design).

## Impact

- Steward: `Steward` (balance, balances), `Balance` (new record; `Now` kept), records' components, `Headers`,
  `AllowanceProperties`/`ConfiguredAllowance` (`remaining-header`), `Estimates`, `Offer`, `Plan`, refusals' text,
  `StewardMetrics`, the Actuator endpoint; tests that check printed lines.
- Quartermaster: `AllowancesController` and `OfferAnswer` on `Balance`; its JavaScript reads `remaining`; its own
  tests and spec lines; Steward 0.8.0 in its pom.
- The betting app: `steward.now(...)`/`.left()` calls (`GoalApiClient`, `OddsCredits`, `LiveRefresher`,
  `OddsCacheService`) on `balance(...)`/`.remaining()`; tests that check printed lines.
- Docs: Allowance Status becomes Balance; "left" becomes "remaining" in the README, the changelog (0.8.0) and the site.
