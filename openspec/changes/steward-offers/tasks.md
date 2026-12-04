# Tasks

## 1. Offers

- [ ] 1.1 `OfferTest` (the football fixtures, a fixed clock): small work just runs, big work asks (15%), what fits (20 of 40 pages), only the important parts (137 of a plan), always ask (`askAbove` 0), nothing held (refused at run); red first
- [ ] 1.2 `Allowance.askAbove()` (0.1) and `Offers` with `Steward.offer(action, units, settings)` and `Plan.offer()`: `Offer`, `Choice`, `Kind`; re-checked when old like any decision; `OfferTest` green; `ClassSizeTest` green

## 2. Configuration

- [ ] 2.1 `ConfiguredAllowancesTest`: `ask-above: 0` read from `steward.allowances.scores-api`; red first
- [ ] 2.2 `ask-above` in `AllowanceProperties` and `ConfiguredAllowance`; test green

## 3. Release

- [ ] 3.1 README: "Show the cost before spending" becomes "Ask before spending" (the offer, its choices, and the two-request pattern for a web app); `ask-above` in Configuration; the docs site rebuilt
- [ ] 3.2 Version 0.3.0; `.\run test` green; `openspec validate --all --strict` clean

## Workflow follow-up

- Quartermaster: a shared pop-up for any `Offer` (its own change).
- The betting app: its cost check through `offer(...)`, `askAbove` 0 (its own change).
