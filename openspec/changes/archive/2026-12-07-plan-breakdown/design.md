# Design

## Decisions

- **`Plan.breakdown()` returns `List<Calls.Answer>`**, one per piece added, in order. No new public types.
- **The plan keeps each list's calls** (read once when added, as their counts are), so a breakdown shows the same calls
  an estimate counted. After `all()` every call is shown as due (numbered, no "not due" reason), matching what `all()` counts.
- **A job's answer:** its action's API, name, priority and unit; `due` and `total` its count; no calls; its cost line as an
  estimate words it ("about 132 calls" once learnt, "up to 40 calls" for a ranged action), via one new `Estimates.amount`
  that `estimate` also uses.
- **After the reset:** the cost line ends " after the reset" ("40 calls after the reset"), rather than a new field,
  so the answer's shape (and every app's JSON) doesn't change.
