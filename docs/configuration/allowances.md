# Allowances

An allowance is how much you may use of one API, such as 1,000
calls a day, and Steward checks every call against it. Declare one for each: in `application.yaml`, as a Spring bean
or as a plain Java class. All three have the same options, listed beside each. Only a usage check that needs something
from outside your configuration, such as a key kept in your app's database, needs a class.

<!-- tabs: on the docs site, these are tabs -->

## In application.yaml

The simplest way, with no code (Spring Boot only). Under `steward.allowances`, by its name:

<!-- code-tabs -->

```yaml
steward:
  allowances:
    scores-api:                  # its name, used everywhere else
      label: Football Scores API
      limit: 1000                # a day: the fallback until the API says its own
      period: day                # starts again at midnight UTC
      reserve: 50                # only essential work may spend these
      headers: x-ratelimit       # where its responses say what's remaining
      stale-if-low: 24h          # only the reserve left: a due read uses what's saved, up to a day old
```

<sub>Example: [Football Scores API](../../README.md#example)</sub>

### Options

| In `application.yaml` | What it sets | Required | Default |
|---|---|---|---|
| `ask-above` | [check with the person](../usage/plan/plans.md#asking-first) before work costing more than this share of what's remaining | no | 0.1 (10%) |
| `charges` | [which responses cost](allowances/which-responses-cost.md), when its headers don't say: `always`, `not-for-errors`, `not-for-empty`, `only-with-data` | no | `always` |
| `fetch` (`path`, `stale-after`) | overrides endpoints' [`@Stale(after)`](../usage/fetch/when-its-due.md) by path, without a rebuild; first match wins: a duration or `forever` | no | none: each endpoint's `@Stale(after)` |
| `headers` | the [usage headers](allowances/usage-headers.md) its responses say what's remaining in: `x-ratelimit`, `ietf`, `ietf-structured` | no | none: Steward counts |
| `label`, `unit` | how it's shown: "Football Scores API"; "calls", "credits" | no | the name; "calls" |
| `limit`, `period` | how many, and how often it starts again (`day`, `month`) | yes | – |
| `mode` | [`individual`](../../README.md#modes) (one person's or app's key) or [`pooled`](../usage/spend/pooled-allowances.md) (one key for everyone) | no | `individual` |
| `optional-floor` | optional work stops below this share of the limit | no | 0.3 (30%) |
| `pace` | a [speed limit](allowances/rate-limits.md) too, e.g. `10/minute` | no | none |
| `pace-wait` | the longest a call waits for a free slot | no | a minute |
| `per-user-limit`, `per-user-period` | pooled: each person's ceiling and how often it starts again, e.g. 50 a day | no | none |
| `recheck-after` | how old the API's number may get before the usage check is asked again | no | 15 minutes |
| `remaining-header`, `limit-header`, `used-header`, `cost-header` | the API's [own header names](allowances/usage-headers.md#its-own-header-names) | no | none |
| `reserve` | kept spare: only essential work may spend it | no | 0 |
| `stale-if-low` | when only the reserve is left, how old saved data a due [read](../usage/fetch/reading.md) may use rather than refusing | no | never |
| `steward.allowances.<name>` | its name, used everywhere else | yes | – |
| `usage-cost` | what one usage check costs, counted each time | no | 0 |
| `usage-url` | the API's usage endpoint, asked for [its own count](allowances/usage-check.md); a class when it needs a key from outside configuration | no | none |
| `used-up-status`, `used-up-retry-after` | which responses mean the API [refused a call](allowances/when-the-api-refuses-a-call.md) as used up | no | 429, over 60s |

<!-- /code-tabs -->

## As A Spring Bean

A class that implements `StewardAllowance`, overriding what it needs, made a bean with `@Component`:

<!-- code-tabs -->

```java
@Component
class ScoresAllowance implements StewardAllowance {
    public String resource() { return "scores-api"; }               // its name, used everywhere else
    public String label() { return "Football Scores API"; }
    public long limit() { return 1000; }                            // a day: the fallback until the API says its own
    public Period period() { return Period.DAY; }                   // starts again at midnight UTC
    public long reserve() { return 50; }                            // only essential work may spend these
    public Headers headers() { return Headers.X_RATELIMIT; }        // where its responses say what's remaining
    public Duration staleIfLow() { return Duration.ofHours(24); }   // only the reserve left: what's saved, up to a day old
}
```

<sub>Example: [Football Scores API](../../README.md#example)</sub>

### Methods

| Method | What it sets | Required | Default |
|---|---|---|---|
| `askAbove()` | [check with the person](../usage/plan/plans.md#asking-first) before work costing more than this share of what's remaining | no | 0.1 (10%) |
| `charges()` | [which responses cost](allowances/which-responses-cost.md), when its headers don't say: `always`, `not-for-errors`, `not-for-empty`, `only-with-data` | no | `always` |
| `headers()` | the [usage headers](allowances/usage-headers.md) its responses say what's remaining in: `x-ratelimit`, `ietf`, `ietf-structured` | no | none: Steward counts |
| `Headers.remaining(...)` | the API's [own header names](allowances/usage-headers.md#its-own-header-names) | no | none |
| `label()`, `unit()` | how it's shown: "Football Scores API"; "calls", "credits" | no | the name; "calls" |
| `limit()`, `period()` | how many, and how often it starts again (`day`, `month`) | yes | – |
| `mode()` | [`individual`](../../README.md#modes) (one person's or app's key) or [`pooled`](../usage/spend/pooled-allowances.md) (one key for everyone) | no | `individual` |
| `optionalFloor()` | optional work stops below this share of the limit | no | 0.3 (30%) |
| `pace()` | a [speed limit](allowances/rate-limits.md) too, e.g. `10/minute` | no | none |
| `pace().waitingAtMost(...)` | the longest a call waits for a free slot | no | a minute |
| `perUser()` | pooled: each person's ceiling and how often it starts again, e.g. 50 a day | no | none |
| `recheckAfter()` | how old the API's number may get before the usage check is asked again | no | 15 minutes |
| `reserve()` | kept spare: only essential work may spend it | no | 0 |
| `resource()` | its name, used everywhere else | yes | – |
| `staleAfter()` | overrides endpoints' [`@Stale(after)`](../usage/fetch/when-its-due.md) by path, without a rebuild; first match wins: a duration or `forever` | no | none: each endpoint's `@Stale(after)` |
| `staleIfLow()` | when only the reserve is left, how old saved data a due [read](../usage/fetch/reading.md) may use rather than refusing | no | never |
| `usage()` | the API's usage endpoint, asked for [its own count](allowances/usage-check.md); a class when it needs a key from outside configuration | no | none |
| `usageCost()` | what one usage check costs, counted each time | no | 0 |
| `usedUp(status, retryAfter)` | which responses mean the API [refused a call](allowances/when-the-api-refuses-a-call.md) as used up | no | 429, over 60s |

<!-- /code-tabs -->

## As A Plain Java Class

In plain Java, Dropwizard, Quarkus or any other app without Spring: the same class without `@Component`. Create
Steward with it once, and keep it for the app's life:

<!-- code-tabs -->

```java
class ScoresAllowance implements StewardAllowance {
    public String resource() { return "scores-api"; }               // its name, used everywhere else
    public String label() { return "Football Scores API"; }
    public long limit() { return 1000; }                            // a day: the fallback until the API says its own
    public Period period() { return Period.DAY; }                   // starts again at midnight UTC
    public long reserve() { return 50; }                            // only essential work may spend these
    public Headers headers() { return Headers.X_RATELIMIT; }        // where its responses say what's remaining
    public Duration staleIfLow() { return Duration.ofHours(24); }   // only the reserve left: what's saved, up to a day old
}

JdbcAllowanceStore store = new JdbcAllowanceStore(dataSource);   // where the count is kept (Storage), or
store.createTable();                                              //   new MemoryAllowanceStore()
Steward steward = new Steward(List.of(new ScoresAllowance()), store);
```

<sub>Example: [Football Scores API](../../README.md#example)</sub>

### Methods

| Method | What it sets | Required | Default |
|---|---|---|---|
| `askAbove()` | [check with the person](../usage/plan/plans.md#asking-first) before work costing more than this share of what's remaining | no | 0.1 (10%) |
| `charges()` | [which responses cost](allowances/which-responses-cost.md), when its headers don't say: `always`, `not-for-errors`, `not-for-empty`, `only-with-data` | no | `always` |
| `headers()` | the [usage headers](allowances/usage-headers.md) its responses say what's remaining in: `x-ratelimit`, `ietf`, `ietf-structured` | no | none: Steward counts |
| `Headers.remaining(...)` | the API's [own header names](allowances/usage-headers.md#its-own-header-names) | no | none |
| `label()`, `unit()` | how it's shown: "Football Scores API"; "calls", "credits" | no | the name; "calls" |
| `limit()`, `period()` | how many, and how often it starts again (`day`, `month`) | yes | – |
| `mode()` | [`individual`](../../README.md#modes) (one person's or app's key) or [`pooled`](../usage/spend/pooled-allowances.md) (one key for everyone) | no | `individual` |
| `optionalFloor()` | optional work stops below this share of the limit | no | 0.3 (30%) |
| `pace()` | a [speed limit](allowances/rate-limits.md) too, e.g. `10/minute` | no | none |
| `pace().waitingAtMost(...)` | the longest a call waits for a free slot | no | a minute |
| `perUser()` | pooled: each person's ceiling and how often it starts again, e.g. 50 a day | no | none |
| `recheckAfter()` | how old the API's number may get before the usage check is asked again | no | 15 minutes |
| `reserve()` | kept spare: only essential work may spend it | no | 0 |
| `resource()` | its name, used everywhere else | yes | – |
| `staleAfter()` | overrides endpoints' [`@Stale(after)`](../usage/fetch/when-its-due.md) by path, without a rebuild; first match wins: a duration or `forever` | no | none: each endpoint's `@Stale(after)` |
| `staleIfLow()` | when only the reserve is left, how old saved data a due [read](../usage/fetch/reading.md) may use rather than refusing | no | never |
| `usage()` | the API's usage endpoint, asked for [its own count](allowances/usage-check.md); a class when it needs a key from outside configuration | no | none |
| `usageCost()` | what one usage check costs, counted each time | no | 0 |
| `usedUp(status, retryAfter)` | which responses mean the API [refused a call](allowances/when-the-api-refuses-a-call.md) as used up | no | 429, over 60s |

<!-- /code-tabs -->

This `steward` is the one the [endpoints](endpoints.md) are given (Without Spring Boot). Without Spring there's
no `application.yaml`, `@Spends`, 503 or Actuator endpoint: one of Steward's [limitations](../limitations.md).

<!-- /tabs -->

`headers` is where the API's responses say what's remaining, so Steward's count matches the API's. Check which your API
sends in [Usage Headers](allowances/usage-headers.md). An allowance is about the whole API: what's
true of one endpoint, such as what it costs or when its data goes stale, is on the endpoint
([Fetch](../usage/fetch.md)).
