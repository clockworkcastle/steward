## 1. Steward

- [x] 1.1 Remove `run(StewardAction, String, Supplier)`; its callers use `action.times(1, settings)`
- [x] 1.2 `CallBuilder.importance(p)` → `priority(p)`
- [x] 1.3 Make `StewardWebController`, `SpendsPostProcessor`, `RefusedAdvice`, `StewardUserFilter`, `StewardActuatorEndpoint` package-private (Actuator still answers over HTTP: `StewardWebApiTest`). `StewardMetrics` stays public: an app without Spring Boot binds it itself (`new StewardMetrics(steward).bindTo(registry)`)
- [x] 1.4 `Job`'s constructor package-private
- [x] 1.5 `public-api.txt` updated; watcher build green for Steward and both apps

## 2. Docs

- [x] 2.1 README (the one-off call's `.priority`, running with settings), CHANGELOG 0.13.0
