## ADDED Requirements

### Requirement: Offers priced from calls lists
A plan part, or an action's confirmation, given without units SHALL be priced from the action's own calls list: its
due calls, or every call with `calls=all`, each at its own cost, "up to" kept; one with neither units nor a calls list
SHALL be refused naming the action. Parts given units SHALL be priced as before.

Checked by: no test yet

#### Scenario: Due calls
- **WHEN** `squads` (`@Cost(1) @UpTo`) lists 44 teams, 30 of them due, and a plan has `{"action": "squads"}`
- **THEN** its All choice costs 30 and reads "up to 30 calls"

#### Scenario: Every call
- **WHEN** the same plan part has `"calls": "all"`
- **THEN** it costs 44 and reads "up to 44 calls"

#### Scenario: Calls of different costs
- **WHEN** `odds` lists 6 competitions at 2 credits each and `GET /api/allowances/actions/odds/confirmation` has no units
- **THEN** All costs 12 credits

#### Scenario: Nothing to count
- **WHEN** `post-match` (no calls list) is in a plan without units
- **THEN** a 400 naming "post-match"
