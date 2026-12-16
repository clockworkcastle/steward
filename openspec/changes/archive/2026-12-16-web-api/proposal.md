## Why

Apps that show Steward's numbers to people (a usage box, a cost badge, a "this will cost…" pop-up) each build the same
small web layer: find an action by name, ask Steward for a confirmation, turn it into JSON. Quartermaster has its own
copy (`Offers`, `Breakdowns`, `OfferAnswer`, `AllowancesController`). That logic is Steward's, so Steward should serve
it, and any Spring Boot app gets it without Quartermaster.

## What Changes

- **Actions by name, in plain Java.** A new `Actions` class holds the app's declared actions and their `Calls` by name
  (two with one name fail at start) and answers: a confirmation for one action and units, a confirmation for several
  as one plan (all on one API), and an action's calls. No Spring; a plain-Java app uses it directly.
- **Answers as plain records** Steward owns: `Confirmation` (ask, why, choices with each part, the API's balance now).
- **A web API in Spring Boot**, read and plan only, never spending, under a configurable base path
  (`steward.web.base-path`, default `/steward`), off with `steward.web.enabled: false`:
  - `GET {base}/allowances`, `GET {base}/allowances/{resource}`
  - `GET {base}/allowances/{resource}/level?each=&low=&medium=`
  - `GET {base}/actions/{action}/confirmation?units=&settings=`
  - `POST {base}/confirmation` with `[{action, units}]`
  - `GET {base}/actions/{action}/calls`
  Errors are ProblemDetail: unknown action or API 400, an action with no calls listed 404.
- **The Actuator endpoint** uses the same `Actions` for its breakdowns (no second lookup).
- **Docs:** a Web API page under Usage (Spring Boot), and how a plain-Java app serves the same answers itself.

## Capabilities

### Modified Capabilities
- `api-allowance`: actions by name, the confirmation answer, the web API and its settings.

## Out of Scope

- Spending through the web API, or running an action. Pages ask; the app's own code runs the work.
- A configurable JSON format. Apps wanting their own turn the web API off and call `Actions` from their own controller.
- Security on the endpoints: they belong to the app, whose own security covers them.
- OpenAPI annotations (springdoc is not a Steward dependency); an app documents them itself if it wants.
- Moving Quartermaster or the betting app over: their own changes (`use-steward-web-api`, `steward-endpoints`).

## Impact

New: `Actions`, `Confirmation`, `StewardWebController`, `steward.web.*` settings. Changed: `StewardEndpoint`,
`StewardAutoConfiguration`. README: Usage → Web API. No new dependencies. Plain-Java apps load no web class.
