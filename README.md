<h1><img src="docs/logo.svg" alt="Steward" height="96"></h1>

*Keeps the provisions and decides how they're shared out.* Part of [Clockwork Castle](https://github.com/clockworkcastle).

**This Java library manages your app's resources and priorities on strictly limited APIs, databases, AI tokens
and more, so the work that matters goes first.**

Free tiers are small: 1,000 calls a day, 500 credits a month. The API serves calls first come, first served, so a
background job can use up the day and the call that mattered fails. Steward decides what the allowance is spent on.

- **Checks every call before it's sent**, and refuses what won't fit, saying why.
- **Puts important work first.** Running low, optional work stops first.
- **Reads the API's own numbers** from its answers. They win over Steward's count.
- **Adds up what your app plans to do**: "249 calls · fits · 653 to spare".
- **Keeps a speed limit** if the API has one too: 10 calls a minute.
- **Guards any method** with `@Spends`: database queries, email, AI clients.
- **Warns** when its numbers and the API's disagree.
- **Shows its numbers** as Micrometer metrics and at `/actuator/steward`.

Small: one jar, no dependencies beyond Spring, two tables in your database (or none: memory).

Not a full rate limiter, and not for budgets shared between machines.

---

**Get started:** [Install](#install) · [Declare an allowance](#declare-an-allowance) · [Guard your HTTP client](#guard-your-http-client) · [Who does what](#who-does-what)

**Everyday use:** [Priorities](#priorities) · [Show it](#show-it) · [Actions and plans](#actions-and-plans) · [Caches](#caches)

**Fine-tuning:** [What counts](#what-counts) · [Speed limits](#speed-limits) · [Warnings](#warnings) · [Where it keeps its numbers](#where-it-keeps-its-numbers)

**More:** [Not just APIs](#not-just-apis) · [Without Spring Boot, and testing](#without-spring-boot-and-testing) · [Metrics and /actuator/steward](#metrics-and-actuatorsteward) · [Why "Steward"?](#why-steward) · [Example projects](#example-projects) · [Build](#build)

The examples are a train times app on a made-up **Example Trains API**: 1,000 calls a day, free.

---

## Install

```xml
<dependency>
  <groupId>io.github.clockworkcastle</groupId>
  <artifactId>steward</artifactId>
  <version>0.1.0</version>
</dependency>
```

Not on Maven Central yet: clone this repo, check out the `v0.1.0` tag and run `mvn install` first.

In a Spring Boot app that's all the setup: you get a `Steward` bean.

## Declare an allowance

One bean per API:

```java
@Component
class TrainsAllowance implements Allowance {
    public String resource() { return "trains-api"; }
    public String label()    { return "Example Trains API"; }
    public long limit()      { return 1000; }                  // a day
    public Period period()   { return Period.DAY; }            // starts again at midnight UTC
    public long reserve()    { return 50; }                    // only essential work may spend these
    public Headers headers() { return Headers.X_RATELIMIT; }   // where its answers say what's left
}
```

Where APIs say what's left:

| Declare | The API sends |
|---|---|
| `Headers.X_RATELIMIT` | `X-RateLimit-Remaining`, `-Limit`, `-Reset` |
| `Headers.IETF_STRUCTURED` | `RateLimit: "default";r=15;t=23` (the IETF's current draft) |
| `Headers.IETF` | `RateLimit-Remaining`, `-Limit`, `-Reset` (earlier drafts) |
| `Headers.left("x-calls-left").withCost("x-call-cost")` | its own names |
| `Headers.NONE` (default) | nothing: Steward counts each call |

Name the headers for the **day's or month's** allowance, not a per-minute limit's.

## Guard your HTTP client

Do this once. Every request is then checked before it's sent, and every answer is read after.

```java
RestClient trains = restClientBuilder
        .requestInterceptor(new StewardGuard(steward, "trains-api", 1))   // 1 call each
        .build();

trains.get().uri("/departures/{station}", "LDS").retrieve().body(Board.class);   // checked, sent, counted
```

Another kind of client? Wrap the call instead: `steward.spend("trains-api", 1, () -> client.departures("LDS"))`.

A refused call throws `Steward.Refused` before anything is sent:

```
1 calls needed, 0 left (50 kept spare) until it resets
```

## Who does what

| Your app | Steward |
|---|---|
| Declares the allowance and its actions | Keeps the count, across restarts |
| Guards its client once | Checks every call, reads every answer |
| Says what matters: departures `ESSENTIAL`, timetables `OPTIONAL` | Stops optional work first |
| Turns its settings into units: "every 1 min for an hour" = 60 | Adds it up, says if it fits, learns the real cost |
| Caches timetables | Says when a refresh is worth it |
| Shows the cost lines and warnings | Writes them, number first |

Steward never reads your settings, so it works the same in every app.

---

## Priorities

| Priority | Goes while | Trains example |
|---|---|---|
| `ESSENTIAL` | anything's left, the reserve too | departures from the station you're standing at |
| `NORMAL` (default) | more than the reserve is left | looking up a route |
| `OPTIONAL` | more than 30% is left | refreshing timetables overnight |

```java
Steward.at(Priority.ESSENTIAL, () -> trains.get().uri("/departures/{s}", here).retrieve().body(Board.class));
Steward.at(Priority.OPTIONAL, () -> refreshTimetables());
```

Every guarded call inside counts at that priority.

## Show it

```java
Steward.Now now = steward.now("trains-api");
now.left();        // 588
now.spent();       // 412
now.available();   // 538: left less the reserve
now.resetsAt();    // 2026-12-05T00:00:00Z
now.fromApi();     // true: "left" is the API's own count

steward.all();     // every allowance, for a settings page
steward.estimate("trains-api", 12).text();   // "12 calls · 538 left"
```

In Spring MVC, turn `Steward.Refused` into a `503` with an `@ExceptionHandler`.

## Actions and plans

Name what your app does, once, with what it costs:

```java
static final Action ROUTE      = Action.of("trains-api", "route", Cost.fixed(2));
static final Action TIMETABLES = Action.of("trains-api", "timetables", Cost.each(1))   // 1 per station
        .ranged().at(Priority.OPTIONAL);                                              // up to that many
static final Action LIVE_BOARD = Action.of("trains-api", "live board", Cost.each(1))   // 1 per refresh
        .stepByStep();
```

| | |
|---|---|
| `Cost.fixed(2)`, `Cost.each(1)`, `Cost.each(1).plus(2)` | 2 calls; 1 per unit; 2 plus 1 per unit |
| `.ranged()` | the units are the most: "up to 40 calls" |
| all-or-nothing (default) | refused before it starts unless its most fits |
| `.stepByStep()` | each call checked; stops when the next won't fit |

**Its cost line**, before a button spends anything:

```java
steward.estimate(TIMETABLES, 40, null).text();            // "up to 40 calls · 652 left" (optional: above 30%)
steward.estimate(LIVE_BOARD, 60, "every 1 min").text();   // "about 57 calls · 902 left"
```

**How many more fit**, e.g. "you can watch about 15 more boards today":

```java
steward.room(LIVE_BOARD, 60, "every 1 min").text();       // "about 15 more (57 calls each, 902 left)"
steward.room(LIVE_BOARD, 60, "every 1 min").times();      // 15
```

"About" means learnt: once an action has run 3 times under the same settings, its cost is the average of its last 10
runs. Settings are yours, named as you like.

**Run it**, and every call inside counts towards the run:

```java
Steward.Ran<Board> ran = steward.run(LIVE_BOARD, 60, "every 1 min", () -> followBoard(station));
ran.spent();     // 57
ran.stopped();   // null, or "Stopped: 1 calls needed, 0 left (50 kept spare) until it resets"
```

**Plans** add actions up before they run:

```java
steward.plan("trains-api")
        .add(ROUTE, 1).add(TIMETABLES, 40)
        .add(LIVE_BOARD, 60, "every 1 min").add(LIVE_BOARD, 60, "every 1 min")
        .total().text();   // "156 calls · fits · 746 to spare"
```

## Caches

**Your app keeps the data; Steward decides whether to spend on fresh data.** The cheapest call is the one you don't
make: keep what you fetch, and refresh it when the allowance can spare it.

**Where to keep it** (Steward works with any of these):

| | Survives a restart | Notes |
|---|---|---|
| Spring's `@Cacheable`, in memory (default, or Caffeine) | No | One annotation on a method |
| `@Cacheable` with Redis | Yes | A separate server to run |
| Your own database tables | Yes | Works offline; you write the save and load |

**`@Cacheable`** goes on a method: the next call with the same arguments gets the remembered answer, so no API call.

```java
@Cacheable("timetables")
public Timetable timetable(String station) {
    return trains.get().uri("/timetables/{s}", station).retrieve().body(Timetable.class);   // guarded: counted
}
```

**When to refresh it** is Steward's part. Ask before spending on optional work:

```java
Steward.Affordable a = steward.affordable("trains-api", 40, Priority.OPTIONAL);
if (a.yes()) refreshTimetables();                      // plenty left: refresh
if (a.useItOrLoseIt()) refreshTomorrowsTimetables();   // lots unused, and the reset is near
```

---

## What counts

If the API says what a call cost (in its headers), Steward uses that. If not, say what it charges for:

```java
public Charges charges() { return Charges.NOT_FOR_EMPTY; }
```

| | Free |
|---|---|
| `ALWAYS` (default) | nothing |
| `NOT_FOR_ERRORS` | errors (4xx, 5xx) |
| `NOT_FOR_EMPTY` | empty answers (204, or no body) |
| `ONLY_WITH_DATA` | errors and empty answers |

When only your app can tell, count from the answer:

```java
steward.spend("trains-api", 1, () -> client.departures(station), board -> board.isEmpty() ? 0 : 1);
```

A `429 Too Many Requests` never counts: the call was refused, not used.

## Speed limits

Some APIs limit speed as well as the total: 1,000 a day **and** 10 a minute. Declare it:

```java
public Pace pace() { return Pace.perMinute(10); }   // default: none
```

A call past the pace waits for the next free slot (up to a minute). One that would wait longer is refused:

```
Too fast: 10 calls a minute, the next can go in 40 s
```

Shorter waits: `Pace.perMinute(10).waitingAtMost(Duration.ofSeconds(5))`. Per second: `Pace.perSecond(2)`.

It's a simple window, for one app. For bursts, several windows or retries, use a full rate limiter such as
Resilience4j beside Steward. A `429 Too Many Requests` never counts against the allowance.

Protecting **your own** server from floods of requests is a gateway's job, not Steward's.

## Warnings

In `steward.now(api).warnings()`. They never change what Steward allows.

| Warning | Usually means |
|---|---|
| "The API says its limit is 500; declared 1000." | the declared limit is wrong |
| "Possibly calls cost about 2 calls each lately, not 1 as declared." | the declared cost is wrong |
| "Possibly something else is using this key: …" | another program shares the key |
| "No usage headers read in the last 20 answers: …" | `headers()` names the wrong ones |
| "Possibly these headers are a rate limit's, not the allowance: …" | they're per-minute headers |
| "Not checked since the restart: …" | kept in memory, waiting for the API's count |

## Where it keeps its numbers

In your database by default (it makes its tables), or in memory:

```yaml
steward:
  store: memory   # or database; default: the database if there is one
```

**In memory**, a restart forgets what was spent:

- Steward catches up from the API's next answer.
- Until then, optional work waits. Normal and essential work go on.
- If the API has a usage endpoint, say how to ask, and it catches up at start-up:

```java
public Count usage() {
    Usage u = usageClient.get().uri("/usage").retrieve().body(Usage.class);   // not through the guard
    return new Count(u.left(), u.limit(), u.resetsAt());
}
```

An API that says nothing at all is safest in the database. In your app's tests, turn the start-up check off, so
no real API is called:

```yaml
steward:
  catch-up-on-start: false
```

### Its tables

Two tables: `steward_allowance` (one row per API) and `steward_run` (what each run of an action cost). They're in
`steward/schema.sql`, in the jar.

**Steward makes them itself** at start-up, if they aren't there. Nothing to do.

Steward is tested on SQLite, and its SQL is plain (no database-specific upserts). The schema uses `TEXT` and
`INTEGER`, which SQLite and PostgreSQL accept. On a database that wants other types (MySQL, Oracle), make the tables
with your own migrations, as below.

### Using Flyway or Liquibase

If your app's migrations should be the only thing changing its database, make the tables there instead. Say a
football app uses Steward directly, with Flyway:

1. Copy `steward/schema.sql` from the jar into a migration: `src/main/resources/db/migration/V7__steward.sql`.
2. Tell Steward not to make them:

   ```yaml
   steward:
     create-tables: false
   ```

3. Add a test that fails if a new Steward adds to its tables, so an upgrade can't slip by:

   ```java
   @Test
   void ourMigrationMakesStewardsTables() throws IOException {
       assertThat(sql("/db/migration/V7__steward.sql")).isEqualTo(sql("/steward/schema.sql"));
   }

   String sql(String file) throws IOException {   // without comments and spacing
       try (InputStream in = getClass().getResourceAsStream(file)) {
           return new String(in.readAllBytes(), UTF_8).replaceAll("--[^\\n]*", "").replaceAll("\\s+", " ").trim();
       }
   }
   ```

When it fails, add a migration with what's new (`V8__steward_more.sql`) and compare both. Steward only ever adds
tables or columns; it never changes or removes them.

[Quartermaster](https://github.com/clockworkcastle/quartermaster) does exactly this (`V2__steward.sql`,
`V3__steward_runs.sql`, and `StewardTableTest`).

---

## Not just APIs

Anything with a limit and a period fits: an AI model's tokens a month, emails a day, storage reads, CI minutes, even
money ("£5 a month", in pence). Declare it with its unit, and spend through Steward around the work.

**Example: a free hosted database** that allows 50,000 row reads a day.

```java
@Component
class DatabaseAllowance implements Allowance {
    public String resource() { return "trains-db"; }
    public String label()  { return "Hosted database"; }
    public String unit()   { return "reads"; }
    public long limit()    { return 50_000; }
    public Period period() { return Period.DAY; }
}
```

Wrap the queries. The cost can come from the answer: here, the rows read.

```java
List<Departure> board = steward.spend("trains-db", 100, () -> repo.departures(station), List::size);
```

Everything else works the same:

- **Priorities:** a traveller's board is `ESSENTIAL`; the nightly stats rebuild is `OPTIONAL`, so it stops first.
- **Actions:** `steward.run(STATS_REBUILD, ...)` learns what a rebuild really reads ("about 12,000 reads").
- **Caches:** reload the timetables only when `affordable(...)` says yes.
- **The provider's own count:** if it has a usage endpoint, `usage()` reads it (providers often count rows scanned,
  not rows returned, so theirs is the truth).

**Or guard the method itself** with `@Spends`, and every call is checked and counted, as the HTTP guard does:

```java
@Spends(resource = "trains-db", cost = 1)
public List<Departure> departures(String station) { ... }
```

It works on any Spring bean's method: a repository, an email sender, an AI client. A call that throws spends
nothing. Give it its own priority with `@Spends(resource = "trains-db", priority = Priority.OPTIONAL)`.

## Without Spring Boot, and testing

```java
AllowanceRepository saved = new AllowanceRepository(JdbcClient.create(dataSource));   // any database
saved.createTable();
Steward steward = new Steward(List.of(new TrainsAllowance()), saved);

Steward inMemory = new Steward(List.of(new TrainsAllowance()), new MemoryAllowanceStore());
```

In tests, pass a fixed clock: `new Steward(allowances, saved, Clock.fixed(tenAm, ZoneOffset.UTC))`.

## Metrics and /actuator/steward

**Metrics:** in an app with Micrometer (Spring Boot's), each allowance becomes meters tagged with its `resource`, ready
for a Grafana dashboard and alerts:

| Meter | What it is |
|---|---|
| `steward.left`, `steward.spent`, `steward.limit` | this period |
| `steward.available` (tag `priority`) | what work at each priority may still spend |
| `steward.refused` | calls refused: too little left, or too fast |
| `steward.warnings` | how many warnings there are now |

**An endpoint:** in an app with Spring Boot Actuator, `/actuator/steward` shows every allowance now, and
`/actuator/steward/{resource}` one. It's read-only, and like any Actuator endpoint it's only served once you expose it:

```yaml
management:
  endpoints:
    web:
      exposure:
        include: steward
```

## Why "Steward"?

In a castle, the steward kept the provisions and decided how they were shared out. Rate limiters pace calls,
metrics measure after the fact, gateways share budgets between machines. Steward is the step before: one app, one
allowance per API, spent on what matters.

## Example projects

| Project | Uses Steward for |
|---|---|
| [Quartermaster](https://github.com/clockworkcastle/quartermaster) | A base for local Spring Boot apps: brings Steward to every app built on it, with `GET /api/allowances` |
| [Sports Betting Assistant](https://github.com/Freid001/sports-betting-assistant) | Two free tiers (500 credits a month, 1,000 calls a day). Moving onto Steward now |

Using Steward? Open a pull request to add your project.

## Build

```
mvn install
```

Rules: `CLAUDE.md`. What it must do: `openspec/specs/`. MIT licence.
