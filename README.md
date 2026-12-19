<h1><img src="docs/logo.svg" alt="Steward" height="96"></h1>

*In a castle, the steward keeps the provisions and decides how they're shared out.* Steward is part of [Clockwork Castle](https://github.com/clockworkcastle).

**Start:** [Install](#install) · [Configuration](docs/configuration.md) ([Endpoints](docs/configuration/endpoints.md) · [Allowances](docs/configuration/allowances.md) · [Storage](docs/configuration/storage.md))<br>
**Guide:** [Usage](docs/usage.md) ([Spend](docs/usage/spend.md) · [Plan](docs/usage/plan.md) · [Fetch](docs/usage/fetch.md)) · [Troubleshooting](docs/troubleshooting.md) · [Monitoring](docs/monitoring.md) · [Testing](docs/testing.md)<br>
**More:** [Glossary](docs/glossary.md) · [Limitations](docs/limitations.md) · [Example Projects](docs/example-projects.md)

### Overview

#### What It Is

Steward is a lightweight Java library for managing the usage of strictly limited APIs. Describe an API's calls once,
and Steward knows every call your app can make: which are due, what they'll cost and whether they fit. It checks and
counts each one, and refetches your data only when it's due. Use it to:

- Stay within a free API tier, often restricted to a small number of requests a day or a month.
- Stop a billed API before you start paying, or before it gets too expensive.
- Keep a copy of an API's data fresh, in your own tables or cache, without spending calls you don't need to.

#### What It Isn't

Steward doesn't replace a gateway or a rate limiter. It won't:

- Protect your own API from too many requests. Use a gateway, such as
  [Spring Cloud Gateway](https://spring.io/projects/spring-cloud-gateway).
- Handle bursts or complex speed limits. Use a rate limiter, such as [Bucket4j](https://github.com/bucket4j/bucket4j).

### Features

- **[Endpoints](docs/configuration/endpoints.md)** – an API described once, as a Spring HTTP interface: every call known, estimates
  worked out, data refetched only when due.
- **[Plans](docs/usage/plan/plans.md)** – what work will cost before it runs, whether it fits and how many times.
- **[Asking First](docs/usage/plan/plans.md#asking-first)** – whether to check with the person before costly work, and a smaller job if the
  whole won't fit.
- **[Priorities](docs/usage/spend/priorities.md)** – less important work stops first when a limit runs low.
- **[Balance](docs/usage/spend/balance.md)** – what's spent and remaining, in sync with the provider's own count.
- **[Calls](docs/usage/plan/work.md#calls)** – the calls behind a cost, which are due now, and in what order.
- **[Usage Level](docs/usage/spend/balance.md#usage-level)** – None, Low, Medium or High: how many runs of a piece of work the allowance covers, and how many more fit now.
- **[Pooled Allowances](docs/usage/spend/pooled-allowances.md)** – one key for everyone: who used what, a ceiling per person, and
  started work keeping what it needs.
- **[Actual Cost](docs/usage/plan/actual-cost.md)** – what calls and runs really cost, learnt from the API's own count.
- **[Spare Capacity](docs/usage/spend/balance.md#spare-capacity)** – background work uses what would otherwise go unused.

### Pick Your Path

Steward can do a little or a lot. Start with the row that matches your app, and add the next ones only when you want
them:

| Your app… | Start with | You get |
|---|---|---|
| already calls the API with Spring's `RestClient` | an [allowance](docs/configuration/allowances.md), and an `AllowanceInterceptor` on the client (as in [HTTP Interface](docs/configuration/endpoints.md#http-interface)) | every call checked before it's sent and counted after; nothing else changes |
| calls it through the vendor's own Java library | an [allowance](docs/configuration/allowances.md), and `steward.spend(...)` or `@Spends` around the SDK's calls ([Vendor SDK](docs/configuration/endpoints.md#vendor-sdk)) | the same, for an SDK Steward can't see into |
| should keep the last calls for what matters | [priorities](docs/usage/spend/priorities.md): `Steward.at(Priority.OPTIONAL, ...)` around background work | background work stops first when the limit runs low |
| needs to know what work costs before it runs | [actions](docs/usage/plan/work.md#actions) and [plans](docs/usage/plan/plans.md) | an [estimate](docs/usage/plan/plans.md#estimate) to show or ask the person, and a smaller job when the whole won't fit |
| keeps a copy of the API's data | the API's calls [as an interface](docs/configuration/endpoints.md#http-interface), with `@Stale(after)` and `@SaveWith` ([Fetch](docs/usage/fetch.md)) | Steward knows every call: it refetches only what's due and prices work with no counts from you |

Each row works on its own; the last is the most Steward can do. The words used throughout are in the
[glossary](docs/glossary.md).

### Modes

An allowance is one of two modes, set with its `mode` option; everything else works the same in both:

- **Individual** (the default) – one account, with nobody's share counted: a person's own key, or a service's key
  that nobody else uses.
- **[Pooled](docs/usage/spend/pooled-allowances.md)** – one key shared by many people, each person's share counted and capped.

An app can mix them, one per allowance: a paid API's key shared by everyone (pooled), beside a free API's key that
only the app itself spends (individual).

### How It Works

On every call:

1. **Check** – is there enough remaining at the call's priority? It asks the [usage check](docs/configuration/allowances/usage-check.md) first if the resource's count is
   old, and refuses the call, saying why, if not.
2. **Wait** – for a free slot, if the resource also has a speed limit.
3. **Send** – the request, untouched.
4. **Count** – from the response: the resource's own count, or your estimated cost. A refused call isn't counted, and
   anything that doesn't add up becomes a warning.

When a limit runs low, less important work stops first: optional work at 30% remaining (configurable), then normal work at
the reserve. Essential work may spend everything.

One call, from your code to the API and back:

```mermaid
sequenceDiagram
    participant App as Your code
    participant S as Steward
    participant API as The API
    App->>S: a call (essential)
    S->>S: enough remaining at this priority?
    alt yes
        S->>API: the request
        API-->>S: the response + X-RateLimit-Remaining: 587
        S->>S: keep 587 (the API's own count)
        S-->>App: the response
    else no
        S-->>App: Steward.Refused: "1 call needed, 0 remaining until it resets"
    end
```

How Steward keeps its count right, and when it can drift, is in [How Calls Are Counted](docs/usage.md#how-calls-are-counted).

**Names.** What your app implements or injects carries Steward's name, so it can't clash with another library's
`Action` or `Endpoints` (Java has no import aliases): `Steward`, `StewardAllowance`, `StewardAction`,
`StewardEndpoints`, `StewardActions`, as Spring's own `JdbcTemplate` and `RestClient` do. What Steward hands back
(`Plan`, `Job`, `Calls`, `Estimate`, `Level`, `Balance`, `ActionInfo`) and the annotations (`@Spends`, `@Cost`…)
are named for what they are; so are `Calls` and `ExpectedPages`, which an app may implement but no other library has.

### Example

Every example in these docs is one app calling a made-up football scores API, with a limit of 1,000 calls a day.

| Endpoint | Gives | Costs |
|---|---|---|
| `GET /fixtures/{league}` | this week's fixtures | 1 call |
| `GET /results/{league}?page=` | last season's results, a page at a time | 1 call a page |
| `GET /teams/{id}/squad` | a team's players | 1 call |
| `GET /odds/{event}?markets=&regions=` | a fixture's odds | 1 call per market per region |
| `GET /matches/{id}/live` | a live match's score and minute | 1 call |
| `GET /matches/{id}/stats` | a live match's stats | 1 call |
| `GET /matches/{id}/events/{n}` | a goal, card or substitution's details | 1 call each |
| `GET /usage` | calls remaining today (read by the [allowance](docs/configuration/allowances/usage-headers.md#not-in-a-header), not the interface) | free |

---

## Install

Steward is one jar, and needs only Java 25.

### From Maven Central

Not yet: Steward isn't on Maven Central. Once it is, this will be all you need:

```xml
<dependency>
  <groupId>io.github.clockworkcastle</groupId>
  <artifactId>steward</artifactId>
  <version>0.15.0</version>
</dependency>
```

### From Source

1. **Clone** – this repo, and check out the `v0.15.0` tag.
2. **Build** – into your local Maven repository:

   ```
   mvn install
   ```

3. **Add** – it to your app, as above.

---

What changed in each version: [CHANGELOG.md](CHANGELOG.md). What it must do: [openspec/specs](openspec/specs). Rules for
working on it: [CLAUDE.md](CLAUDE.md). MIT licence.
