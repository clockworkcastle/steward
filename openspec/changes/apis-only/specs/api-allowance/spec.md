## MODIFIED Requirements

### Requirement: Any method guarded
A Spring bean's method marked `@Spends(resource, cost)` SHALL be checked before each call, at its own priority if it
gives one (refused when the allowance can't take it, and paced) and counted after; a call that throws SHALL spend
nothing. `spend(resource, most, call, cost)`, counting from the result, SHALL keep working, deprecated, until 1.0.

Checked by: `SpendsTest`

#### Scenario: Three reads a day
- **WHEN** a method costing 1 and one costing 2 have been called on an allowance of 3 reads a day
- **THEN** the next call is refused before it runs: "1 read needed, 0 remaining until it resets"
