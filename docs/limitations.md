# Limitations

Where Steward falls short, and what to do about it:

- **Reactive and streaming calls** – `steward.spend` counts when a call returns, so a reactive `WebClient` (whose
  `Mono` returns before anything is sent) needs `.block()` inside it. There's no reactive interceptor yet.
- **Searches** – each different search adds a row to `steward_fetch` (the call and when, never the results), and those
  rows aren't cleared yet. Prefer searching your own copy where you can: see [Searches](usage/fetch/searches.md).
- **Used up, then upgraded** – if the free allowance runs out and you then buy a bigger plan, Steward has 0 remaining and
  sends nothing, so no response comes back with the new numbers. It catches up when the period resets, or sooner if the
  API has a usage check (asked again once its number is 15 minutes old).
- **An API that never says its limit** – in its headers or a usage check. Then the limit you declare is all Steward
  knows. Don't hard-code it: put it in `application.yaml` (`steward.allowances.<name>.limit`) or let your app's
  settings change it, so a user who upgrades can say so.
- **Several apps on one key** – each keeps its own count. With usage headers they stay close to the API's count,
  since every response brings it; without them, each only counts its own calls. Priorities apply within one app, not
  across them. Give each app its own key where the API allows.
- **Endpoints need Spring's `RestClient`** – an HTTP service group whose client is `WebClient` isn't counted, and
  each endpoint must be one method (two with the same name and number of parameters stop the start).
- **Repeated work isn't an endpoint yet** – a live match's refreshes still go through an [action](usage/plan/work.md#actions)
  (`every(…).over(…)`), and several endpoints can't yet be one unit of work.
- **Spring Boot gets the most** – in other Java apps, [without Spring](configuration/allowances.md#as-a-plain-java-class), allowances are declared in code, a client other than Java's
  `HttpClient` is defined call by call (`steward.spend`), and there's no Actuator endpoint.

Some things Steward [deliberately doesn't do](../README.md#what-it-isnt).
