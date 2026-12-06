## 1. Java

- [ ] 1.1 `Breakdown` interface, `Call`, `Answer`, `Item`, `Breakdown.of`
- [ ] 1.2 `Steward.breakdown(Breakdown)`: numbering, counts, unit, cost line (`Units`); no calls, nothing held
- [ ] 1.3 `BreakdownTest`: the Squads and Credits scenarios; an empty list ("0 calls")

## 2. Endpoint

- [ ] 2.1 `StewardEndpoint` takes the `Breakdown` beans; `{api}/{action}` read; 404 when none; duplicate → startup error
- [ ] 2.2 `StewardAutoConfigurationTest` / endpoint test: declared answers, undeclared 404

## 3. Release

- [ ] 3.1 README section (plain Java and Spring), spec "Checked by" lines, changelog
- [ ] 3.2 pom 0.4.0; `mvn verify` green; `openspec validate breakdowns --strict`; tag `v0.4.0` (the user pushes)
