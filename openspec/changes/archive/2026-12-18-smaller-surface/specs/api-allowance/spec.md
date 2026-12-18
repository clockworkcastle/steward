## MODIFIED Requirements

### Requirement: A one-off call
A call that isn't defined SHALL be checked before it runs and counted after, at its cost and priority (`.priority(p)`, else the caller's); one whose cost
is known only from its response SHALL be checked at its most and counted at what the response says. One that throws
SHALL spend nothing.

Checked by: `HandCallsTest`

#### Scenario: Plain
- **WHEN** `steward.call("scores-api").run(() -> sdk.fixtures("PL"))` runs with 902 left
- **THEN** 901 are left

#### Scenario: Nothing for an empty one
- **WHEN** a call is at most 100, counted as 0 when its list is empty, and the SDK returns an empty list
- **THEN** it's checked against 100 before it runs, and nothing is counted

#### Scenario: Its own priority
- **WHEN** `steward.call("scores-api").priority(OPTIONAL).run(...)` runs with 250 of 1,000 left (under the 30% floor)
- **THEN** it is refused before it runs

### Requirement: Names that can't clash
The types an app implements or injects SHALL carry Steward's name (`Steward`, `StewardAllowance`, `StewardAction`,
`StewardEndpoints`, `StewardActions`); what Steward hands back
(`Plan`, `Job`, `Calls`, `Level`, `ActionInfo`…) and its annotations SHALL keep plain names. Steward's
own Spring wiring (`StewardWebController`, `StewardActuatorEndpoint`, `StewardUserFilter`,
`SpendsPostProcessor`, `RefusedAdvice`) SHALL NOT be public.

Checked by: `NamesTest`, `PublicApiTest`

#### Scenario: Another library's Action
- **WHEN** an app's file imports Steward's action interface and another library's `Action`
- **THEN** both are imported by name, since Steward's is `StewardAction`; no class named `Action`, `Allowance`, `Endpoints` or `Actions` is left in Steward's package
