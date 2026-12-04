<h1><img src="docs/logo.svg" alt="Steward" height="96"></h1>

*Keeps the provisions and decides how they're shared out.* Part of [Clockwork Castle](https://github.com/clockworkcastle).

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
- it keeps it **in your app's database**, so it survives restarts, or **in memory** if you'd rather not (it catches
  up from the API's own count after a restart); an answer that says nothing wipes nothing.

- **priorities**: running low, background work stops first, normal work at the reserve; essential work may spend it;
- a **guard on your HTTP client**, so every request is checked and every answer read, and nothing slips past;
- **warnings** when its numbers and the API's disagree, saying how sure it is.

- **actions and plans**: named actions with costs ("6 calls", "up to 75 calls"), what their runs really cost learnt per
  setting ("about 81 calls"), and plans added up before they run ("249 calls · fits · 653 to spare").

**Coming next** (`openspec/changes/steward-costs`): metrics for Micrometer and Grafana.

**Lightweight:** a jar under 30 KB, about 600 lines, no dependencies beyond Spring (`spring-jdbc`, Spring Boot's
auto-configuration), one table in your existing database (or none: memory). Nothing extra to run.

**Not a rate limiter.** A rate limit is speed (10 calls a minute); an allowance is the total (1,000 calls a day).
Steward keeps the total and spends it by priority; for the speed, put a rate limiter beside it ([Rate limits](#rate-limits)).
Not for budgets shared between machines either: there, an API gateway.

---

## Contents

1. [Install](#install)
2. [Declare an allowance](#declare-an-allowance)
3. [Guard your HTTP client](#guard-your-http-client)
4. [Priorities](#priorities)
5. [Spend through it by hand](#spend-through-it-by-hand)
6. [Is optional work affordable? (caches)](#is-optional-work-affordable-caches)
7. [Actions and plans](#actions-and-plans)
8. [When the numbers disagree](#when-the-numbers-disagree)
9. [Rate limits](#rate-limits)
10. [Show it](#show-it)
11. [Who does what: your app and Steward](#who-does-what-your-app-and-steward)
12. [Not just APIs](#not-just-apis)
13. [Without Spring Boot](#without-spring-boot)
14. [Testing your app](#testing-your-app)
15. [How it keeps its numbers](#how-it-keeps-its-numbers)
16. [Metrics (planned)](#metrics-planned)
17. [Why it exists](#why-it-exists)
18. [Example projects](#example-projects)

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

That's all the setup. In a Spring Boot app, Steward's auto-configuration gives you a `Steward` bean keeping every
`Allowance` bean you declare: in your database if the app has one (it makes its table if it isn't there), else in
memory. To choose:

```yaml
steward:
  store: memory     # or database; default auto: the database if there is one
```

**In memory**, a restart forgets what was spent, so Steward catches up from the API's own count: the first answer's
headers, or the API's usage check (below) once the app has started. Until it knows, background work waits; normal
and essential work go on. An API that says nothing (`Headers.NONE`, no usage check) stays that way until its period
starts again, so keep those in the database.

## Declare an allowance

One bean per API. The examples here are a stock app on a made-up **Example Prices API**: 1,000 calls a day free.

```java
import io.github.clockworkcastle.steward.Allowance;

@Component
class PricesAllowance implements Allowance {
    public String api()    { return "prices-api"; }            // your id for the API
    public String label()  { return "Example Prices API"; }    // its name on your pages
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
| `Headers.IETF_STRUCTURED` | the IETF's current draft: `RateLimit: "default";r=15;t=23` and `RateLimit-Policy: "default";q=100;w=86400` |
| `Headers.IETF` | `RateLimit-Remaining`, `-Limit`, `-Reset` (seconds from now), as in its earlier drafts |
| `Headers.left("x-requests-remaining").withCost("x-requests-last")` | its own names: what's left, and what this call cost |
| `Headers.NONE` (the default) | nothing: Steward counts the declared cost per call |

Name the headers that give the **allowance** (the day's or the month's). Some APIs' `X-RateLimit-*` headers give a
per-minute rate limit instead; pointed at those, Steward would take "9 left this minute" for the day, so it warns when
an allowance's reset keeps coming round within the hour.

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

**An API with a usage endpoint** (it says what's left when asked, not in every answer): say how to ask, and
Steward asks when it doesn't know (after a restart in memory) or when you call `steward.catchUp("prices-api")`.

```java
@Override
public Count usage() {
    Usage u = usageClient.get().uri("/account/usage").retrieve().body(Usage.class);   // not through the guard
    return new Count(u.remaining(), u.limit(), u.resetsAt());                          // null: it doesn't say that
}
```

Make that call without the guard (a usage check is usually free, and the guard would count it).

## Guard your HTTP client

The easiest way, and the safest: guard the client once, and every request on it is checked before it's sent and
every answer (errors too) is read after: what's left, when it resets, what the call really cost. The request and the
answer go through untouched; nothing needs wiring call by call, and nothing slips past.

```java
RestClient prices = restClientBuilder
        .requestInterceptor(new StewardGuard(steward, "prices-api", 1))   // 1: what a request is declared to cost
        .build();

prices.get().uri("/quote?symbol={s}", symbol).retrieve().body(Quote.class);   // checked, sent, counted
```

(The guard needs `spring-web`, which any app using `RestClient` or `RestTemplate` has.)

## Priorities

Work says how much it matters, and that decides how far into the allowance it may go:

| Priority | Allowed while | For |
|---|---|---|
| `ESSENTIAL` | anything's left (it may spend the reserve) | what a decision depends on now: a price alert about to fire |
| `NORMAL` (the default) | more than the reserve is left | what someone just asked for: opening their watchlist |
| `BACKGROUND` | more than 30% is left (`backgroundFloor()`) | refreshing caches, prefetching: filling in a year of price history overnight |

It's the same idea as an email service sending password resets before newsletters: running low, background work
stops first, then normal work at the reserve. Run work at a priority, and every guarded
request inside it counts at that priority:

```java
Steward.at(Priority.BACKGROUND, () -> backfillHistory());   // stops early when the allowance runs low
Steward.at(Priority.ESSENTIAL, () -> prices.get().uri("/quote?symbol={s}", alert.symbol()).retrieve().body(Quote.class));
```

## Spend through it by hand

Without a guard (another kind of client), wrap the call. Steward checks first, runs it, then records what it spent. A call that throws
spends nothing.

```java
@Service
class Quotes {
    private final Steward steward;
    private final PricesClient client;

    Quote quote(String symbol) {
        return steward.spend("prices-api", 1, () -> client.quote(symbol));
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
for (String symbol : watchlist) {
    try {
        results.add(steward.spend("prices-api", 1, () -> client.quote(symbol)));
    } catch (IllegalStateException low) {
        warnings.add("Stopped: " + low.getMessage());   // e.g. "1 calls needed, 0 left (50 kept spare) until it resets"
        break;
    }
}
```

Read the answer's numbers yourself and hand them over (the guard does this for you):

```java
steward.answered("prices-api", response.getHeaders()::getFirst, 1);    // reads what the allowance's Headers name
steward.refused("prices-api", response.getHeaders()::getFirst);        // a 429: reads them, spends nothing
steward.said("prices-api", left, limit, resetsAt);                      // or the numbers themselves (null: not said)
```

## Is optional work affordable? (caches)

The cheapest call is the one you don't make: keep what you fetch, and refresh it when the allowance can spare it.
Steward doesn't cache (your app or Spring's `@Cacheable` does); it says whether a refresh is worth it now:

```java
Steward.Affordable a = steward.affordable("prices-api", 20, Priority.BACKGROUND);
if (a.yes())  refreshWatchlists();            // plenty left: refresh
else          serveWhatsSaved();              // running low: skip it
if (a.useItOrLoseIt()) backfillHistory();     // lots unused and the reset is near: it would be lost anyway
```

## Actions and plans

Name what your app does with an API, once, with what it costs: Steward adds up the units, checks it at its
priority, learns what its runs really cost, and adds up plans before anything runs.

```java
static final Action REFRESH  = Action.of("prices-api", "watchlist refresh", Cost.each(1));           // 1 per symbol
static final Action BACKFILL = Action.of("prices-api", "history backfill", Cost.each(1))
        .ranged().at(Priority.BACKGROUND);                                                        // up to 1 per day
static final Action FEED     = Action.of("prices-api", "live prices", Cost.each(3)).stepByStep(); // 3 per symbol
```

| | |
|---|---|
| `Cost.each(1)`, `Cost.fixed(3)`, `Cost.each(1).plus(2)` | 1 per unit; 3 whatever the units; 2 plus 1 per unit |
| `.ranged()` | the units you pass are the most it might need: "up to 75 calls" |
| all-or-nothing (the default) | refused before it starts unless its most fits: a batch |
| `.stepByStep()` | each call checked; it stops where the allowance can't take the next: a feed, a loop |
| `.at(Priority.BACKGROUND)` | its priority (default `NORMAL`) |

**Before a button spends anything**, its line, number first:

```java
steward.estimate(REFRESH, 6, null).text();             // "6 calls · 902 left"
steward.estimate(BACKFILL, 75, null).text();           // "up to 75 calls · 902 left"
steward.estimate(FEED, 30, "every 2 min").text();      // "about 81 calls · 707 left": learnt from its runs
```

**Run it**, and every guarded call (or `spend`) inside counts towards the run, at the action's priority:

```java
Steward.Ran<Quotes> ran = steward.run(FEED, symbols.size(), "every 2 min", () -> fetchLivePrices(symbols));
ran.spent();       // 84: what this run really cost
ran.stopped();     // null, or "Stopped: 1 calls needed, 0 left (50 kept spare) until it resets"
```

An all-or-nothing action that might not fit is refused (`Steward.Refused`) before any call. What finished runs
cost is kept per action and **settings** (yours, named as you like: `"every 2 min"`): once there are 3 runs, an
action's likely cost is the average of its last 10, so a setting's real cost shows up after a few runs.

**Plans** add actions up before they run: all-or-nothing ones at their most, step-by-step ones at their likely cost,
against what's left less the reserve:

```java
steward.plan("prices-api")
        .add(REFRESH, 6).add(REFRESH, 3)
        .add(FEED, 30, "every 2 min").add(FEED, 30, "every 2 min").add(FEED, 30, "every 2 min")
        .total().text();                                // "249 calls · fits · 653 to spare"

steward.plan("prices-api").add(BACKFILL, 950).afterTheReset(BACKFILL, 120, null)
        .total().text();                                // "950 calls · 48 short · 120 after the reset"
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
| "Not checked since the restart: background work waits until the API says its count." | certain | kept in memory, restarted, and the API hasn't said its count yet |
| "Possibly these headers are a rate limit's, not the allowance: their reset keeps coming round within the hour." | possible: it came round 3 times | `headers()` names a per-minute limit's headers |

Warnings never change what Steward does: it keeps trusting the API's count. They're in `steward.now(api).warnings()`;
`now(api).fromApi()` says whether "left" came from the API or is Steward's own count.

## Rate limits

Steward keeps the **total** (1,000 calls a day); it doesn't pace calls (5 a minute). Many APIs have both, so Steward
makes sure the pace doesn't upset its numbers:

- a `429 Too Many Requests` **spends nothing**: the call was refused, not used. What its headers say is still read,
  since some APIs also answer 429 when the allowance itself has run out;
- it **warns** when an allowance's headers look like a per-minute limit's (see the warnings above).

For the pace, put a rate limiter beside it, such as Resilience4j's:

```java
RateLimiter perMinute = RateLimiter.of("prices", RateLimiterConfig.custom()
        .limitForPeriod(5)                               // 5 calls a minute
        .limitRefreshPeriod(Duration.ofMinutes(1))
        .timeoutDuration(Duration.ofSeconds(60))         // wait up to a minute for a slot
        .build());

Quote quote = perMinute.executeSupplier(() ->
        prices.get().uri("/quote?symbol={s}", symbol).retrieve().body(Quote.class));   // paced, then guarded
```

Resilience4j decides **when** a call may go; Steward decides **whether** it's worth spending on. Neither protects
your own server from floods of requests (DoS): that's a gateway's or a firewall's job.

## Show it

```java
Steward.Now now = steward.now("prices-api");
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
steward.estimate("prices-api", 12).text();     // "12 calls · 538 left"
steward.estimate("prices-api", 600).text();    // "600 calls needed, 538 left until it resets"
steward.estimate("prices-api", 600).fits();    // false
```

**What work at a priority may still spend:** `steward.available("prices-api", Priority.BACKGROUND)`.

**An answer's usage**, e.g. for a JSON answer's metadata:

```java
Steward.Usage u = steward.usage("prices-api", 2);    // spent 2, left 536, resets 2026-12-05T00:00:00Z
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
stock app refreshes its watchlists' prices every N minutes, with price alerts on or off in its settings:

| Your app | Steward |
|---|---|
| Declares the allowance: 1,000 calls a day, 50 spare, `X_RATELIMIT` headers | Keeps it: spent, left, the reset, across restarts |
| Guards its prices client once | Checks each request before it's sent; reads each answer |
| Says what work is: opening a watchlist is `NORMAL`, a price alert `ESSENTIAL`, the overnight history backfill `BACKGROUND` | Lets each go as far as its priority allows; stops background work first |
| Turns its settings into units and declares its actions: "every 10 min, 2 watchlists" = 6 refreshes an hour x 2 symbols | Adds them up, says if that fits ("288 calls · fits · 614 to spare"), enforces it, and learns what runs really cost |
| Caches the prices it fetched, and asks `affordable(...)` before refreshing | Says yes, no, or "use it or lose it" |
| Shows Steward's cost lines and warnings on its pages | Writes them, number first |

Change a setting (every 5 minutes instead of 10) and the app's next sum doubles; Steward never reads the app's
settings, which is how it stays the same for every app.

## Not just APIs

An allowance is a name, a unit, a limit and a period, so anything metered fits: a free database's reads or writes a
day, an AI model's tokens a month, emails or texts a day, a storage service's operations. Use `spend`/`spent` around
the work (the guard is for HTTP; for a database, wrap its queries or a repository's methods), with the unit it counts
in (`"reads"`, `"tokens"`).

## Without Spring Boot

Steward is plain Java underneath. Give it the allowances and a store: a `JdbcClient` on any database, or memory:

```java
DataSource ds = ...;                                             // SQLite, H2, PostgreSQL...
AllowanceRepository saved = new AllowanceRepository(JdbcClient.create(ds));
saved.createTable();                                             // safe to run again
Steward steward = new Steward(List.of(new PricesAllowance()), saved);

Steward inMemory = new Steward(List.of(new PricesAllowance()), new MemoryAllowanceStore());
inMemory.catchUp();                                              // ask the usage checks, after a restart
```

## Testing your app

Give Steward a fixed clock to test periods and resets without waiting:

```java
Instant tenAm = Instant.parse("2026-12-04T10:00:00Z");
Steward today = new Steward(List.of(prices), saved, Clock.fixed(tenAm, ZoneOffset.UTC));
today.spent("prices-api", 900);

Steward tomorrow = new Steward(List.of(prices), saved, Clock.fixed(Instant.parse("2026-12-05T00:00:01Z"), ZoneOffset.UTC));
assert tomorrow.now("prices-api").spent() == 0;   // a new day: started again
```

Use a temporary SQLite file (or an in-memory database) for `saved`, as Steward's own tests do.

## How it keeps its numbers

In the database, one row per API in `steward_allowance` (`steward/schema.sql`); in memory, the same numbers in a map:

| Column | What it is |
|---|---|
| `api` | your id for the API |
| `call_limit` | what a period gives, as the API last said (null: as declared) |
| `remaining` | left, as the API last said less what's been spent since (null: not said, so limit less spent) |
| `resets_at` | when it starts again (ISO-8601 UTC) |
| `checked_at` | when the API last said |
| `spent` | spent this period |

And one row per finished run of an action in `steward_run`: `api`, `action`, `settings`, `cost`, `ran_at` (kept 90
days; the likely cost uses the last 10).

If you make your tables with migrations (Flyway, Liquibase), you can make this one there too: the schema is safe to
run again, and Steward only ever adds to it.

## Metrics (planned)

Steward's numbers (left, spent, available at each priority, refusals, warnings per API) published to Micrometer
(Spring's), so a Grafana dashboard can chart them next to Spring's own request timings, and alert before a free tier
runs out.

## Why it exists

Every app on a rationed API needs this, and nothing we know of does it: rate limiters (Bucket4j, Resilience4j) pace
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
