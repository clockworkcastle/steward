## 1. Steward

- [ ] 1.1 Remove `run(StewardAction, String, Supplier)`; its callers use `action.times(1, settings)`
- [ ] 1.2 `CallBuilder.importance(p)` → `priority(p)`
- [ ] 1.3 Make `StewardWebController`, `SpendsPostProcessor`, `RefusedAdvice`, `StewardMetrics`, `StewardUserFilter`, `StewardActuatorEndpoint` package-private, one at a time, keeping any Spring needs public (noted here)
- [ ] 1.4 `Job`'s constructor package-private
- [ ] 1.5 `public-api.txt` updated; watcher build green for Steward and both apps

## 2. Docs

- [ ] 2.1 README (the one-off call's `.priority`, running with settings), CHANGELOG 0.13.0
