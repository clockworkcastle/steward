## ADDED Requirements

### Requirement: Saved responses
Steward SHALL answer a GET from a saved response, without calling or counting, while a cache rule for its path says it
is fresh; otherwise it SHALL call, count and save a 200 response. It SHALL never save auth headers or secret
parameters, and SHALL mark each response's source.

Checked by: `ResponseCacheTest`

#### Scenario: Fresh
- **WHEN** `/fixtures/**` is fresh for 6h and GET /fixtures/PL was saved 2 hours ago
- **THEN** the saved response is returned with `X-Steward-Cache: hit; age=7200`, and nothing is spent

#### Scenario: Too old
- **WHEN** the same response was saved 7 hours ago
- **THEN** the API is called, 1 call is counted, and the new response is saved

#### Scenario: Low
- **WHEN** only the reserve is left, the call is NORMAL, `stale-if-low` is 24h and the saved response is 8 hours old
- **THEN** it's returned with `X-Steward-Cache: stale; age=28800` instead of being refused

#### Scenario: Asked for fresh
- **WHEN** the call is inside `Steward.fresh(...)` and its saved response is fresh
- **THEN** the API is called and counted

#### Scenario: No key saved
- **WHEN** GET /odds?apiKey=…&sport=football is saved with `secret-params: [apiKey]`
- **THEN** the saved request is /odds?sport=football
