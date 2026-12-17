## ADDED Requirements

### Requirement: Calls lists price each call
Each call in a calls answer SHALL carry its own cost (an endpoint call's, else the action's per unit), and the answer's
total SHALL be the sum of the due calls' costs, "up to" kept for an action that is.

Checked by: `CallsPricesTest`

#### Scenario: Calls of different costs
- **WHEN** a match result list has 12 due calls of 2 credits each
- **THEN** each item says 2 and the total reads "24 credits"

#### Scenario: Plain calls
- **WHEN** a list of plain calls for an action of 1 call a unit has 3 due
- **THEN** each item says 1 and the total reads "3 calls", as before

### Requirement: An action priced from its fields
`Actions.price(action, units, fields)` and `GET {base}/actions/{action}/price` SHALL answer what an action costs for
those values and units (default 1), as a number and in words, making no calls and holding nothing.

Checked by: `ActionPricesTest`, `StewardWebControllerTest`

#### Scenario: From a field
- **WHEN** `@StewardApi("odds-api") @Cost(1) record ExtraMarkets(@CostEach String markets)` is priced with `markets=btts,totals`
- **THEN** it answers 2 and "2 credits"

#### Scenario: Worked out, times units
- **WHEN** `record LiveRefresh(boolean commentary)` (2, 3 with commentary) is priced with `commentary=true` and `units=4`
- **THEN** it answers 12 and "12 calls"

#### Scenario: A missing field
- **WHEN** `extra-markets` is priced without `markets`
- **THEN** a 400 naming "markets"
