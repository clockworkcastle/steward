# Steward

**Keeps your app within its API allowances.**

An outside API often comes with an allowance: 1,000 calls a day, 500 credits a month. Steward keeps a Spring Boot app
within it: it refuses a call before it would overspend, records what each call spent, takes the API's own count when
an answer gives one, starts again each period, and keeps all of it in the app's database across restarts. An answer
that says nothing wipes nothing.

It needs only Java 25, Spring and a database (Spring's `JdbcClient`). Add the jar and a Spring Boot app gets a
`Steward`, keeping the app's `Allowance` beans; its table (`steward_allowance`) is made if it isn't there.

## Declare an allowance

```java
@Component
class WeatherAllowance implements Allowance {
    public String api() { return "weather-api"; }
    public String label() { return "Example Weather API"; }
    public long limit() { return 1000; }                   // a period's calls
    public Period period() { return Period.DAY; }          // starts again at midnight UTC (MONTH: on the 1st)
    public long reserve() { return 50; }                   // kept spare for what matters most
}
```

## Spend through it

```java
Forecast f = steward.spend("weather-api", 1, () -> client.forecast(city));   // refused (IllegalStateException) if it can't take 1
steward.said("weather-api", left, limit, resetsAt);   // what the answer's headers said (null: not said)
```

A call that throws spends nothing. For a call whose cost is known only once it answers: `steward.check(api, most)`
first, then `steward.spent(api, cost)`.

## Show it

- `steward.now(api)` and `steward.all()`: limit, spent, left, kept spare, when it starts again.
- `steward.usage(api, spent)`: an answer's usage (spent, left, resets).
- `steward.estimate(api, cost).text()`: a pop-up's cost line, number first: `12 calls · 488 left`.

## Why it exists

Every app with a paid or rationed API needs this, and nothing official does it: Resilience4j and Bucket4j limit
*rates* (calls a second), not a *budget* (calls a month) read back from the vendor. If allowances outgrow it (many
users, shared budgets), the next step is a metering service or an API gateway.

## Build

```
mvn install
```

puts it in your local Maven repository, where your apps find it (`io.github.clockworkcastle:steward`). From the
Projects folder, `.\run test` builds it with Quartermaster and the apps.

## Specs

What it must do: `openspec/specs/` (OpenSpec). Planned: `openspec/changes/steward-costs` (action costs, ranges,
measured costs, plans).
