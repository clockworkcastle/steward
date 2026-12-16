## 1. Actions in plain Java

- [ ] 1.1 `ActionsTest`: one action, a plan, two APIs, duplicates, unknown name, negative units, an action's calls (the scenarios in the spec)
- [ ] 1.2 `Actions` and the `Confirmation` / `Choice` / `Part` records (fields as Quartermaster's `OfferAnswer`)
- [ ] 1.3 `StewardEndpoint` takes its calls lists from `Actions`; its tests still green

## 2. The web API

- [ ] 2.1 `StewardWebControllerTest` (MockMvc): each endpoint, the 400s and 404, another base path, off
- [ ] 2.2 `StewardWebController` and its scoped `@RestControllerAdvice`; `steward.web.enabled` / `steward.web.base-path` in the configuration metadata
- [ ] 2.3 Auto-configuration: servlet web app with Spring MVC only; `NoWebTest` checks plain Java loads no web class

## 3. Docs and wrap-up

- [ ] 3.1 README: Usage → Web API (Spring Boot): the settings (Config | Options), the endpoints table, an example answer (Output), turning it off and serving your own format; Without Spring Boot: calling `Actions` (Code | Methods)
- [ ] 3.2 Move the betting-app tasks (7.x) out of `api-endpoints` to the betting app's `steward-endpoints` change
- [ ] 3.3 CHANGELOG; `openspec validate --all --strict`; `.\run test` green; site rebuilt
