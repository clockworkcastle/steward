## ADDED Requirements

### Requirement: One call without an interface
A call made without an interface SHALL be described once, with only what it needs: which allowance it spends, its cost
(1 unless given), and its importance (the caller's priority unless given). It SHALL be checked before it runs and
counted after, and one that throws SHALL spend nothing.

Checked by: `CallBuilderTest`

#### Scenario: A plain call
- **WHEN** 902 of 950 are left and `steward.call("scores-api").run(() -> sdk.fixtures("PL"))` runs
- **THEN** the SDK is called once and 901 are left

#### Scenario: Its own importance
- **WHEN** 200 of 950 are left (under the 30% floor) and a call is marked optional
- **THEN** it's refused (`Steward.Refused`) before the SDK is called, and 200 are still left

#### Scenario: A cost worked out from its arguments
- **WHEN** an odds call for 2 markets in 3 regions is given a cost of 6 and 902 are left
- **THEN** 896 are left after it

### Requirement: A cost from the response
A call whose cost is known only from its response SHALL be checked at the most it may cost, then counted at what the
response says.

Checked by: `CallBuilderTest`

#### Scenario: Nothing for an empty one
- **WHEN** a call is at most 100, counted as 0 when its list is empty, and the SDK returns an empty list
- **THEN** it's checked against 100 before it runs, and nothing is counted

### Requirement: Stale-after without an interface
A read of a call named with its arguments SHALL fetch and save only when it's never been fetched, its data has gone
stale, or its `has` check says the data is gone; otherwise it SHALL read the saved copy without calling. A save that
fails SHALL note nothing, so the call stays due.

Checked by: `CallBuilderTest`

#### Scenario: Not stale yet
- **WHEN** `fixtures(PL)`, stale after 6h, was fetched at 08:00 and is read at 10:00
- **THEN** the saved copy is read, the SDK isn't called, and nothing is counted

#### Scenario: Stale
- **WHEN** the same call is read at 15:00
- **THEN** the SDK is called once, the response is saved, the read returns the new copy, and the fetch log says 15:00

#### Scenario: A failed save
- **WHEN** the saver throws "the table is locked"
- **THEN** the read throws it, the call is counted, and `fixtures(PL)` is still due

### Requirement: Saved data when low
When only the reserve is left, a read of a named call SHALL use a saved copy up to the allowance's `stale-if-low` old
rather than be refused.

Checked by: `CallBuilderTest`

#### Scenario: Low
- **WHEN** only the reserve is left, `stale-if-low` is 24h, and `fixtures(PL)` was fetched 9 hours ago
- **THEN** the read returns the saved copy instead of being refused

### Requirement: The spend forms until 1.0
`steward.spend(resource, cost, call)`, `spend(resource, cost, priority, call)` and `spend(resource, most, call, cost)`
SHALL keep working, deprecated, until 1.0, and do what the builder does.

Checked by: `CallBuilderTest`

#### Scenario: An old form
- **WHEN** `steward.spend("scores-api", 1, () -> sdk.fixtures("PL"))` runs with 902 left
- **THEN** 901 are left, as with the builder
