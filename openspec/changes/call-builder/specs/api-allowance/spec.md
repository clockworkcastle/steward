## ADDED Requirements

### Requirement: A call defined by hand
A call SHALL be definable without an interface, once, with what an interface method's annotations say: its cost (a
number, or from its argument; 1 unless given), importance (the caller's unless given), stale-after, saver and `has`,
pages, for-each values (with a most while not known, and a call to make first), and step by step. Calling it directly
SHALL check, send, count, save and note it, as an endpoint call is.

Checked by: `HandCallsTest`

#### Scenario: Called directly
- **WHEN** 902 of 950 are left and `fixtures.call("PL")` runs, with a saver
- **THEN** the SDK is called once, the response is saved, 901 are left, and the fetch log notes `fixtures(PL)`

#### Scenario: Its own importance
- **WHEN** 200 of 950 are left (under the 30% floor) and `results` is defined as optional
- **THEN** `results.call("PL")` is refused before the SDK is called, and 200 are still left

#### Scenario: A cost from its argument
- **WHEN** `odds` costs markets × regions, 2 markets in 3 regions, with 902 left
- **THEN** a call leaves 896

### Requirement: Reads of a call defined by hand
A read SHALL fetch and save only when the call has never been fetched, its data has gone stale, or `has` says it's
gone; otherwise it SHALL read the saved copy without calling. When only the reserve is left, it SHALL use a saved copy
up to `stale-if-low` old rather than be refused. A save that fails SHALL note nothing.

Checked by: `HandCallsTest`

#### Scenario: Not stale yet
- **WHEN** `fixtures(PL)`, stale after 6h, was fetched at 08:00 and is read at 10:00
- **THEN** the saved copy is read, the SDK isn't called, and nothing is counted

#### Scenario: Stale
- **WHEN** it's read at 15:00
- **THEN** the SDK is called once, the response saved, the new copy read, and the fetch log says 15:00

#### Scenario: Low
- **WHEN** only the reserve is left, `stale-if-low` is 24h, and it was fetched 9 hours ago
- **THEN** the read returns the saved copy instead of being refused

#### Scenario: A failed save
- **WHEN** the saver throws "the table is locked"
- **THEN** the read throws it, the call is counted, and `fixtures(PL)` is still due

### Requirement: Pages of a call defined by hand
A call with pages SHALL be called page by page, each checked and counted, until the response says it's the last or
the most is reached; estimates SHALL count the most until its page count is learnt.

Checked by: `HandCallsTest`

#### Scenario: Two pages
- **WHEN** `results` has at most 5 pages and its second page says it's the last
- **THEN** a plan estimates "up to 5 calls", and its run spends 2

### Requirement: Plans of calls defined by hand
A call defined with for-each values SHALL be plan work, as an endpoint's calls are: estimated, broken down, confirmed,
listed as due and run, with `after` calls first, all or none unless step by step.

Checked by: `HandCallsTest`

#### Scenario: Due ones
- **WHEN** `fixtures` is for each of PL, ELC and FAC, and PL was fetched just now
- **THEN** a plan of its calls estimates "2 calls · 852 remaining · fits 426 times" (50 kept in reserve)

#### Scenario: Values not known yet
- **WHEN** `squad` is for each team in what's saved, up to 4, after `fixtures`, and nothing is saved
- **THEN** the estimate says "up to 4 calls", and a run makes `fixtures` first, then the squads it lists

### Requirement: The rest, for calls defined by hand
A `stale-after` rule SHALL match a call defined by hand by its name, overriding its own; its own rule from its argument
(as a `StalenessPolicy` is for endpoints) SHALL be asked first; `refetch` and `savedOnly` SHALL apply to its reads; and
calling it directly while it isn't stale SHALL be warned about, as for endpoints.

Checked by: `HandCallsTest`

#### Scenario: Overridden in configuration
- **WHEN** `fixtures` is stale after 1h, a rule says `call: fixtures` is stale after 6h, and PL was fetched at 10:00
- **THEN** at 12:00 a read of PL doesn't call

#### Scenario: A Refresh button
- **WHEN** PL was fetched a minute ago and a read runs inside `Endpoints.refetch(...)`
- **THEN** it's fetched again

#### Scenario: Called again and again
- **WHEN** `fixtures.call("PL")` runs 10 times in a day while PL isn't stale
- **THEN** a warning reads "fixtures(PL) called 10 times today while fresh: read it from where it's saved"

### Requirement: The API's numbers from an SDK
A call defined by hand SHALL take the API's own numbers from its response when told where they are, as from headers:
the count follows them, its cost is learnt, and a declared cost far from it is warned about.

Checked by: `HandCallsTest`

#### Scenario: What the SDK shows
- **WHEN** a call declared at 1 returns a result whose usage says 587 remaining, after 590 before it
- **THEN** 587 are left, and after 3 such calls a warning says it costs about 3, not 1

#### Scenario: Through a wrapped HttpClient
- **WHEN** a call defined by hand sends its request through Steward's wrapped `HttpClient`
- **THEN** it's counted once, from the response's headers

### Requirement: A one-off call
A call that isn't defined (no name) SHALL be checked before it runs and counted after, at its cost and importance; one
whose cost is known only from its response SHALL be checked at its most and counted at what the response says. One
that throws SHALL spend nothing.

Checked by: `HandCallsTest`

#### Scenario: Plain
- **WHEN** `steward.call("scores-api").run(() -> sdk.fixtures("PL"))` runs with 902 left
- **THEN** 901 are left

#### Scenario: Nothing for an empty one
- **WHEN** a call is at most 100, counted as 0 when its list is empty, and the SDK returns an empty list
- **THEN** it's checked against 100 before it runs, and nothing is counted

### Requirement: The spend forms until 1.0
`steward.spend(resource, cost, call)`, `spend(resource, cost, priority, call)` and `spend(resource, most, call, cost)`
SHALL keep working, deprecated, until 1.0.

Checked by: `HandCallsTest`

#### Scenario: An old form
- **WHEN** `steward.spend("scores-api", 1, () -> sdk.fixtures("PL"))` runs with 902 left
- **THEN** 901 are left, as with `steward.call`
