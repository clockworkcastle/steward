# Steward

**Spend a small API allowance on what matters.**

Steward tracks your app's API usage against the API's own count, puts important calls first, and skips the rest
when you're running low. It's most useful on **free tiers**, where every call counts: 1,000 calls a day, 500 credits
a month.

The API would stop you at its limit anyway, but first come, first served: a background refresh can spend the last
calls of the day, and the call that mattered fails later. Steward decides what the allowance is spent on before the
API decides by accident:

- it **refuses a call before it's sent** when the allowance can't take it, saying why;
- it keeps a **reserve** for what matters most;
- it **takes the API's own count** when an answer gives one (it wins over ours), and **starts again each period**;
- it keeps it **in your app's database**, so it survives restarts; an answer that says nothing wipes nothing.

**Coming next** (`openspec/changes/steward-costs`): priorities (essential, normal, background), "is a refresh
affordable now?" for caches, a guard on your HTTP client so nothing slips past, warnings when its numbers and the
API's disagree, and plans ("249 calls · fits · 653 to spare").

**Lightweight:** a 17 KB jar, about 300 lines, no dependencies beyond Spring (`spring-jdbc`, Spring Boot's
auto-configuration), one table in your existing database. Nothing extra to run.

**Not a rate limiter.** A rate limit is speed (10 calls a second: Bucket4j, Resilience4j); an allowance is the total
(1,000 calls a day). Steward keeps the total in step with the vendor and spends it by priority; use a rate limiter
beside it if the API has both. Not for budgets shared between machines either: there, an API gateway.

---

## Contents

1. [Install](#install)
2. [Declare an allowance](#declare-an-allowance)
3. [Spend through it](#spend-through-it)
4. [Read back what the API says](#read-back-what-the-api-says)
5. [Show it](#show-it)
6. [What happens when it runs out](#what-happens-when-it-runs-out)
7. [Without Spring Boot](#without-spring-boot)
8. [Testing your app](#testing-your-app)
9. [How it keeps its numbers](#how-it-keeps-its-numbers)
10. [Why it exists](#why-it-exists)

---

## Install

```xml
<dependency>
  <groupId>io.github.clockworkcastle</groupId>
  <artifactId>steward</artifactId>
  <version>0.1.0-SNAPSHOT</version>
</dependency>
```

(Not on Maven Central yet: `mvn install` in this folder puts it in your local Maven repository.)

That's all the setup. In a Spring Boot app with a database, Steward's auto-configuration gives you a `Steward` bean,
keeping every `Allowance` bean you declare, and makes its table if it isn't there.

## Declare an allowance

One bean per API:

```java
import io.github.clockworkcastle.steward.Allowance;

@Component
class WeatherAllowance implements Allowance {
    public String api()    { return "weather-api"; }           // your id for the API
    public String label()  { return "Example Weather API"; }   // its name on your pages
    public long limit()    { return 1000; }                    // what a period gives
    public Period period() { return Period.DAY; }              // starts again at midnight UTC
    public long reserve()  { return 50; }                      // optional: kept spare for what matters most
}
```

An API that counts **credits** (one request can cost several) or resets **monthly**:

```java
@Component
class CreditsAllowance implements Allowance {
    public String api()    { return "credits-api"; }
    public String label()  { return "Example Credits API"; }
    public String unit()   { return "credits"; }               // default: "calls"
    public long limit()    { return 500; }
    public Period period() { return Period.MONTH; }            // starts again on the 1st, UTC
}
```

## Spend through it

**The usual way:** wrap the call. Steward checks first, runs it, then records what it spent. A call that throws
spends nothing.

```java
@Service
class Forecasts {
    private final Steward steward;
    private final WeatherClient client;

    Forecast forecast(String city) {
        return steward.spend("weather-api", 1, () -> client.forecast(city));
    }
}
```

**A cost known only once it answers** (e.g. a request priced per item returned): check the most it could cost, then
record what it did cost.

```java
steward.check("credits-api", 10);                  // refused now if 10 might not fit
Odds odds = client.odds(markets);
steward.spent("credits-api", odds.markets().size());
```

**Several calls in a loop:** spend each one, so it stops as soon as the allowance can't take the next.

```java
for (String city : cities) {
    try {
        results.add(steward.spend("weather-api", 1, () -> client.forecast(city)));
    } catch (IllegalStateException low) {
        warnings.add("Stopped: " + low.getMessage());   // e.g. "1 calls needed, 0 left (50 kept spare) until it resets"
        break;
    }
}
```

## Read back what the API says

Many APIs say what's left in their answers' headers. Hand that to Steward: its count wins over ours, and it's kept.
Anything the answer doesn't say (`null`) changes nothing.

```java
ResponseEntity<String> res = restClient.get().uri("/forecast?city={c}", city).retrieve().toEntity(String.class);
steward.said("weather-api",
        number(res.getHeaders().getFirst("X-RateLimit-Remaining")),   // left
        number(res.getHeaders().getFirst("X-RateLimit-Limit")),       // limit
        null);                                                        // when it resets, if the API says (an Instant)
```

With `spend(...)` and `said(...)` together, Steward stays right even when other programs use the same key.

## Show it

```java
Steward.Now now = steward.now("weather-api");
now.limit();       // 1000
now.spent();       // 412    this period
now.left();        // 588
now.reserve();     // 50
now.available();   // 538    left less the reserve: what ordinary calls may spend
now.resetsAt();    // 2026-12-05T00:00:00Z
now.checkedAt();   // when the API last said (null: never)

steward.all();     // every allowance, in the order declared: e.g. for a settings page
```

**A cost line before a button spends anything** (number first):

```java
steward.estimate("weather-api", 12).text();    // "12 calls · 538 left"
steward.estimate("weather-api", 600).text();   // "600 calls needed, 538 left until it resets"
steward.estimate("weather-api", 600).fits();   // false
```

**An answer's usage**, e.g. for a JSON answer's metadata:

```java
Steward.Usage u = steward.usage("weather-api", 2);   // spent 2, left 536, resets 2026-12-05T00:00:00Z
```

## What happens when it runs out

`check` and `spend` throw an `IllegalStateException` saying why, before any call is made:

```
5 credits needed, 3 left until it resets
11 calls needed, 10 left (50 kept spare) until it resets
```

In a Spring MVC app, turn it into a `503 Service Unavailable` (Problem Details) with an `@ExceptionHandler`, or let
your existing error handling do it. An API Steward doesn't know (no `Allowance` declared) is an
`IllegalArgumentException`.

## Without Spring Boot

Steward is plain Java underneath. Give it the allowances and a `JdbcClient` on any database:

```java
DataSource ds = ...;                                             // SQLite, H2, PostgreSQL...
AllowanceRepository saved = new AllowanceRepository(JdbcClient.create(ds));
saved.createTable();                                             // safe to run again
Steward steward = new Steward(List.of(new WeatherAllowance()), saved);
```

## Testing your app

Give Steward a fixed clock to test periods and resets without waiting:

```java
Instant tenAm = Instant.parse("2026-12-04T10:00:00Z");
Steward today = new Steward(List.of(weather), saved, Clock.fixed(tenAm, ZoneOffset.UTC));
today.spent("weather-api", 900);

Steward tomorrow = new Steward(List.of(weather), saved, Clock.fixed(Instant.parse("2026-12-05T00:00:01Z"), ZoneOffset.UTC));
assert tomorrow.now("weather-api").spent() == 0;   // a new day: started again
```

Use a temporary SQLite file (or an in-memory database) for `saved`, as Steward's own tests do.

## How it keeps its numbers

One row per API in `steward_allowance` (`steward/schema.sql`):

| Column | What it is |
|---|---|
| `api` | your id for the API |
| `call_limit` | what a period gives, as the API last said (null: as declared) |
| `remaining` | left, as the API last said less what's been spent since (null: not said, so limit less spent) |
| `resets_at` | when it starts again (ISO-8601 UTC) |
| `checked_at` | when the API last said |
| `spent` | spent this period |

If you make your tables with migrations (Flyway, Liquibase), you can make this one there too: the schema is safe to
run again, and Steward only ever adds to it.

## Why it exists

Every app on a rationed API needs this, and nothing we know of does it: rate limiters (Bucket4j, Resilience4j) count
calls in the app, without the vendor's count or any idea which calls matter; metrics (Micrometer) measure after the
fact; gateways and metering services are for budgets shared between machines. Steward is the step before those: one
app, one allowance per API, spent by priority. (In a castle household the steward kept the provisions and decided
how they were shared out.)

## Build and contribute

```
mvn install
```

From the Projects folder, `.\run test` builds Steward with Quartermaster and the apps that use it. The rules are in
`CLAUDE.md`; what it must do is in `openspec/specs/`.

MIT licence.
