## ADDED Requirements

### Requirement: Breakdowns in plans
A breakdown SHALL be work a plan, a run or a usage level takes: counted as its due calls, or with `all()` as every
call it lists, due or not.

Checked by: `BreakdownTest`

#### Scenario: The due calls
- **WHEN** "lookups" (1 each) lists 3 calls, 2 of them due, and the plan is `add(lookups)` with 902 to spend
- **THEN** `estimate()` reads "2 calls · 902 remaining · fits 451 times"

#### Scenario: From fresh
- **WHEN** the same breakdown is added as `lookups.all()`
- **THEN** `estimate()` reads "3 calls · 902 remaining · fits 300 times", and its answer lists 3 due calls

#### Scenario: Nothing due
- **WHEN** none of its calls are due
- **THEN** `estimate()` costs 0 and fits
