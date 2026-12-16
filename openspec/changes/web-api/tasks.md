## 1. Actions in plain Java

- [x] 1.1 `ActionsByNameTest`: one action, a plan, two APIs, duplicates, unknown name, negative units, an action's calls (the scenarios in the spec)
- [x] 1.2 `Actions` and the `Confirmation` / `Choice` / `Part` records (fields as Quartermaster's `OfferAnswer`)
- [x] 1.3 `StewardEndpoint` takes its calls lists from `Actions`; its tests still green

## 2. The web API

- [x] 2.1 `StewardWebControllerTest` (MockMvc): each endpoint, the 400s and 404, another base path, off
- [x] 2.2 `StewardWebController` and its scoped `@RestControllerAdvice`; `steward.web.enabled` / `steward.web.base-path` in the configuration metadata
- [x] 2.3 Auto-configuration: servlet web app with Spring MVC only; `NoSpringTest` uses `Actions` with no Spring at all

## 3. Docs and wrap-up

- [x] 3.1 README: Usage → Web API (Spring Boot): the settings (Config | Options), the endpoints table, an example answer (Output), turning it off and serving your own format; Without Spring Boot: calling `Actions` (Code | Methods)
- [x] 3.2 Move the betting-app tasks (7.x) out of `api-endpoints` to the betting app's `steward-endpoints` change
- [x] 3.3 CHANGELOG; `openspec validate --all --strict`; `.\run test` green; site rebuilt
