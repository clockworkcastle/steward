# Steward

**Spend a small allowance on what matters.**

Steward manages a metered resource, usually an API's allowance: it tracks your app's usage against the provider's
own count, puts important work first, and skips the rest when you're running low. It's most useful on **free
tiers**, where every call counts: 1,000 calls a day, 500 credits a month.

The API would stop you at its limit anyway, but first come, first served: a background refresh can spend the last
calls of the day, and the call that mattered fails later. Steward decides what the allowance is spent on before the
API decides by accident:

- it **refuses a call before it's sent** when the allowance can't take it, saying why;
- it keeps a **reserve** for what matters most;
- it **takes the API's own count** when an answer gives one (it wins over ours), and **starts again each period**;
- it keeps it **in your app's database**, so it survives restarts; an answer that says nothing wipes nothing.

- **priorities**: running low, background work stops first, normal work at the reserve; essential work may spend it;
- a **guard on your HTTP client**, so every request is checked and every answer read, and nothing slips past;
- **warnings** when its numbers and the API's disagree, saying how sure it is.

**Coming next** (`openspec/changes/steward-costs`): named actions with costs, "up to" ranges, costs measured from real
runs, and plans ("249 calls · fits · 653 to spare").

**Lightweight:** a 17 KB jar, about 300 lines, no dependencies beyond Spring (`spring-jdbc`, Spring Boot's
auto-configuration), one table in your existing database. Nothing extra to run.

**Not a rate limiter.** A rate limit is speed (10 calls a second: Bucket4j, Resilience4j); an allowance is the total
(1,000 calls a day). Steward keeps the total in step with the vendor and spends it by priority; use a rate limiter
beside it if the API has both. Not for budgets shared between machines either: there, an API gateway.

---

## Contents

1. [Install](#install)
2. [Declare an allowance](#declare-an-allowance)
3. [Guard your HTTP client](#guard-your-http-client)
4. [Priorities](#priorities)
5. [Spend through it by hand](#spend-through-it-by-hand)
6. [Is optional work affordable? (caches)](#is-optional-work-affordable-caches)
7. [When the numbers disagree](#when-the-numbers-disagree)
8. [Show it](#show-it)
9. [Who does what: your app and Steward](#who-does-what-your-app-and-steward)
10. [Not just APIs](#not-just-apis)
11. [Without Spring Boot](#without-spring-boot)
12. [Testing your app](#testing-your-app)
13. [How it keeps its numbers](#how-it-keeps-its-numbers)
14. [Why it exists](#why-it-exists)
15. [Example projects](#example-projects)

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
    public long reserve()  { return 50; }                      // optional: only essential work may spend it
    public Headers headers() { return Headers.X_RATELIMIT; }   // where its answers say what's left (see below)
}
```

**Where the API says its numbers.** Most APIs put what's left in their answers' headers, each its own way; you say
which, and Steward reads them:

| Declare | For an API that sends |
|---|---|
| `Headers.X_RATELIMIT` | `X-RateLimit-Remaining`, `-Limit`, `-Reset` (seconds since 1970) |
| `Headers.IETF` | `RateLimit-Remaining`, `-Limit`, `-Reset` (seconds from now) |
| `Headers.left("x-requests-remaining").withCost("x-requests-last")` | its own names: what's left, and what this call cost |
| `Headers.NONE` (the default) | nothing: Steward counts the declared cost per call |

An API that counts **credits** (one request can cost several) or resets **monthly**:

```java
@Component
class CreditsAllowance implements Allowance {
    public String api()    { return "credits-api"; }
    public String label()  { return "Example Credits API"; }
    public String unit()   { return "credits"; }               // default: "calls"
    public long limit()    { return 500; }
    public Period period() { return Period.MONTH; }            // starts again on the 1st, UTC
    public Headers headers() { return Headers.left("x-requests-remaining").withCost("x-requests-last"); }
}
```

## Guard your HTTP client

The easiest way, and the safest: guard the client once, and every request on it is checked before it's sent and
every answer (errors too) is read after: what's left, when it resets, what the call really cost. The request and the
answer go through untouched; nothing needs wiring call by call, and nothing slips past.

```java
RestClient weather = restClientBuilder
        .requestInterceptor(new StewardGuard(steward, "weather-api", 1))   // 1: what a request is declared to cost
        .build();

weather.get().uri("/forecast?city={c}", city).retrieve().body(Forecast.class);   // checked, sent, counted
```

(The guard needs `spring-web`, which any app using `RestClient` or `RestTemplate` has.)

## Priorities

Work says how much it matters, and that decides how far into the allowance it may go:

| Priority | Allowed while | For |
|---|---|---|
| `ESSENTIAL` | anything's left (it may spend the reserve) | what a decision depends on now |
| `NORMAL` (the default) | more than the reserve is left | what someone just asked for |
| `BACKGROUND` | more than 30% is left (`backgroundFloor()`) | refreshing caches, prefetching, tidying up |

Running low, background work stops first, then normal work at the reserve. Run work at a priority, and every guarded
request inside it counts at that priority:

```java
Steward.at(Priority.BACKGROUND, () -> refreshAllForecasts());   // stops early when the allowance runs low
Steward.at(Priority.ESSENTIAL, () -> weather.get().uri("/alerts").retrieve().body(Alerts.class));
```

## Spend through it by hand

Without a guard (another kind of client), wrap the call. Steward checks first, runs it, then records what it spent. Steward checks first, runs it, then records what it spent. A call that throws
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

Read the answer's numbers yourself and hand them over (the guard does this for you):

```java
steward.answered("weather-api", response.getHeaders()::getFirst, 1);   // reads what the allowance's Headers name
steward.said("weather-api", left, limit, resetsAt);                     // or the numbers themselves (null: not said)
```

## Is optional work affordable? (caches)

The cheapest call is the one you don't make: keep what you fetch, and refresh it when the allowance can spare it.
Steward doesn't cache (your app or Spring's `@Cacheable` does); it says whether a refresh is worth it now:

```java
Steward.Affordable a = steward.affordable("weather-api", 20, Priority.BACKGROUND);
if (a.yes())  refreshForecasts();             // plenty left: refresh
else          serveWhatsSaved();              // running low: skip it
if (a.useItOrLoseIt()) prefetchTomorrow();    // lots unused and the reset is near: it would be lost anyway
```

## When the numbers disagree

Every answer that says what's left is compared with what Steward expected. When something doesn't add up, it says
so, and how sure it is:

| Warning | Sure? | Usually means |
|---|---|---|
| "The API says its limit is 500; declared 1000." | certain: the API said it | the declared limit is wrong |
| "Possibly calls cost more than declared: about 2 calls each lately." | possible: 3 of the last 5 calls | the declared cost is wrong |
| "Possibly something else is using this key: the API's count fell 30 more than our calls lately." | possible: 3 answers in a row | another program shares the key |
| "No usage headers read in the last 20 answers: possibly the wrong header names." | possible | `headers()` names the wrong ones |

Warnings never change what Steward does: it keeps trusting the API's count. They're in `steward.now(api).warnings()`;
`now(api).fromApi()` says whether "left" came from the API or is Steward's own count.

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

**What work at a priority may still spend:** `steward.available("weather-api", Priority.BACKGROUND)`.

**An answer's usage**, e.g. for a JSON answer's metadata:

```java
Steward.Usage u = steward.usage("weather-api", 2);   // spent 2, left 536, resets 2026-12-05T00:00:00Z
```

**When it runs out**, `check`, `spend` and the guard throw an `IllegalStateException` saying why, before any call
is made:

```
5 credits needed, 3 left until it resets
11 calls needed, 10 left (50 kept spare) until it resets
21 calls needed, 20 left for background work (it stops below 30%) until it resets
```

In a Spring MVC app, turn it into a `503 Service Unavailable` (Problem Details) with an `@ExceptionHandler`, or let
your existing error handling do it. An API Steward doesn't know (no `Allowance` declared) is an
`IllegalArgumentException`.

## Who does what: your app and Steward

Steward knows allowances, priorities and sums; your app knows what its work is and what its settings mean. Say a
weather app refreshes a city's forecast every N minutes, with severe-weather alerts on or off in its settings:

| Your app | Steward |
|---|---|
| Declares the allowance: 1,000 calls a day, 50 spare, `X_RATELIMIT` headers | Keeps it: spent, left, the reset, across restarts |
| Guards its weather client once | Checks each request before it's sent; reads each answer |
| Says what work is: a user's search is `NORMAL`, an alert `ESSENTIAL`, the hourly refresh `BACKGROUND` | Lets each go as far as its priority allows; stops background work first |
| Turns its settings into costs: "every 10 min, alerts on" = 6 refreshes an hour x 2 calls = 12 an hour | Says if that fits ("288 calls · fits · 614 to spare") and enforces it |
| Caches what it fetched, and asks `affordable(...)` before refreshing | Says yes, no, or "use it or lose it" |
| Shows Steward's cost lines and warnings on its pages | Writes them, number first |

Change a setting (every 5 minutes instead of 10) and the app's next sum doubles; Steward never reads the app's
settings, which is how it stays the same for every app.

## Not just APIs

An allowance is a name, a unit, a limit and a period, so anything metered fits: a free database's reads or writes a
day, an AI model's tokens a month, emails or texts a day, a storage service's operations. Use `spend`/`spent` around
the work (the guard is for HTTP; for a database, wrap its queries or a repository's methods), with the unit it counts
in (`"reads"`, `"tokens"`).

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

## Metrics (planned)

Steward's numbers (left, spent, available at each priority, refusals, warnings per API) published to Micrometer
(Spring's), so a Grafana dashboard can chart them next to Spring's own request timings, and alert before a free tier
runs out.

## Why it exists

Every app on a rationed API needs this, and nothing we know of does it: rate limiters (Bucket4j, Resilience4j) count
calls in the app, without the vendor's count or any idea which calls matter; metrics (Micrometer) measure after the
fact; gateways and metering services are for budgets shared between machines. Steward is the step before those: one
app, one allowance per API, spent by priority. (In a castle household the steward kept the provisions and decided
how they were shared out.)

## Example projects

Projects using Steward, to see it in real code:

| Project | What it uses Steward for |
|---|---|
| [Quartermaster](https://github.com/clockworkcastle/quartermaster) | A base for local Spring Boot apps: brings Steward to every app built on it, makes its table, and serves `GET /api/allowances` for a settings page |
| [Sports Betting Assistant](https://github.com/Freid001/sports-betting-assistant) | Two free tiers: The Odds API (500 credits a month) and GOAL API (1,000 calls a day). Moving onto Steward now: guarded clients, live odds essential, background refreshes background |

Using Steward in your project? Open a pull request to add it here.

## Build and contribute

```
mvn install
```

From the Projects folder, `.\run test` builds Steward with Quartermaster and the apps that use it. The rules are in
`CLAUDE.md`; what it must do is in `openspec/specs/`.

MIT licence.
