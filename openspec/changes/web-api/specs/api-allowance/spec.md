## ADDED Requirements

### Requirement: Actions by name
`Actions` SHALL hold an app's declared actions and their calls lists by name, in plain Java, and answer a confirmation
for one action and units, a confirmation for several as one plan, and an action's calls. Two actions or two calls
lists with one name SHALL fail at start; an unknown name or negative units SHALL be an `IllegalArgumentException`.

Checked by: `ActionsByNameTest`

#### Scenario: One action
- **WHEN** "squads" (up to 1 call each, normal) is asked for 12 units with 900 of 1,000 remaining and 50 spare
- **THEN** `ask` is false and the one choice is All: "up to 12 calls · 850 remaining", fits

#### Scenario: Two with one name
- **WHEN** two actions named "squads" are given
- **THEN** start fails with "Two actions are named \"squads\""

#### Scenario: Unknown
- **WHEN** "nothing" is asked for
- **THEN** an IllegalArgumentException "No action named \"nothing\" is declared"

### Requirement: One plan, one API
A confirmation for several actions SHALL be one plan, and every action in it SHALL be on the same API.

Checked by: `ActionsByNameTest`

#### Scenario: Fits partly
- **WHEN** a plan of 6 fixtures, 6 results and 75 squads is asked with 110 remaining and 50 spare
- **THEN** `ask` is true, All isn't offered, and What Fits is "60 calls · squads 48 of the 75"

#### Scenario: Two APIs
- **WHEN** a plan has "squads" (scores-api) and "odds" (odds-api)
- **THEN** an IllegalArgumentException "One plan is for one API: odds is odds-api, not scores-api"

### Requirement: The web API
In a Spring Boot servlet app with Spring MVC, Steward SHALL serve, under `steward.web.base-path` (default `/steward`):
`GET /allowances`, `GET /allowances/{resource}`, `GET /allowances/{resource}/level`,
`GET /actions/{action}/confirmation`, `POST /confirmation` and `GET /actions/{action}/calls`. They SHALL make no API
calls and spend or hold nothing.

Checked by: `StewardWebControllerTest`

#### Scenario: Balance
- **WHEN** `GET /steward/allowances/scores-api` with 900 of 1,000 remaining
- **THEN** 200 with `remaining` 900 and `limit` 1000

#### Scenario: Level
- **WHEN** `GET /steward/allowances/odds-api/level?each=23&low=60&medium=25` on 500 credits a month
- **THEN** HIGH, 21 runs, "about 21 a month at 23 credits each"

#### Scenario: No calls list
- **WHEN** `GET /steward/actions/highlights/calls` and "highlights" has none
- **THEN** a 404 whose `detail` says "\"highlights\" has no calls list"

#### Scenario: Another base path
- **WHEN** `steward.web.base-path: /api/steward`
- **THEN** `GET /api/steward/allowances` answers and `GET /steward/allowances` is a 404

### Requirement: Web API errors
The web API's errors SHALL be ProblemDetail: an unknown action or API 400, an action with no calls list 404.

Checked by: `StewardWebControllerTest`

#### Scenario: Unknown action
- **WHEN** `GET /steward/actions/nothing/confirmation?units=1`
- **THEN** a 400 whose `detail` names "nothing"

### Requirement: The web API can be off
With `steward.web.enabled: false`, or in a plain-Java or non-web app, Steward SHALL register no controller and load no
web class.

Checked by: `StewardWebControllerTest` (off), `NoSpringTest` (plain Java)

#### Scenario: Off
- **WHEN** `steward.web.enabled: false`
- **THEN** there is no `StewardWebController` bean and `GET /steward/allowances` is a 404
