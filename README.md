<h1><img src="docs/logo.svg" alt="Steward" height="96"></h1>

*Keeps the provisions and decides how they're shared out.* Part of [Clockwork Castle](https://github.com/clockworkcastle).

**This Java library manages your app's resources and priorities on strictly limited APIs, databases, AI tokens
and more, so the work that matters goes first.**

**Contents:** [Why Steward](#why-steward) · [Install](#install) · [Set up](#set-up) · [Configuration](#configuration) ·
[Usage](#usage) · [How calls are counted](#how-calls-are-counted) · [Rate limits](#rate-limits) · [Warnings](#warnings) ·
[Storage](#storage) · [Monitoring](#monitoring) · [Testing](#testing) · [Example projects](#example-projects) ·
[Build](#build)

The examples are a football app on a made-up **Football Scores API**: fixtures, results and live match stats,
1,000 calls a day, free.

---

## Why Steward

Free tiers are small: 1,000 calls a day, 500 credits a month. An API serves calls first come, first served, so a
background job can use up the day, and the call that mattered (the live score of the match you're watching) fails.
Steward decides what the allowance is spent on.

- **Checks every call before it's sent**, and refuses what won't fit, saying why.
- **Puts important work first.** Running low, optional work stops first.
- **Reads the API's own numbers** from its answers. They win over Steward's count.
- **Estimates what your app plans to do**: "about 132 calls · 6 more matches today".
- **Keeps to a rate limit** if the API has one too: 10 calls a minute.
- **Guards any method** with `@Spends`: database queries, email, AI clients.
- **Warns** when its numbers and the API's disagree.
- **Shows its numbers** as Micrometer metrics and at `/actuator/steward`.

Small: one jar, no dependencies beyond Spring, two tables in your database (or none: memory). Not a full rate
limiter, and not for budgets shared between machines.

**Who does what:**

| Your app | Steward |
|---|---|
| Declares the allowance and its actions | Keeps the count, across restarts |
| Guards its HTTP client once | Checks every call, reads every answer |
| Says what matters: live scores `ESSENTIAL`, last season's results `OPTIONAL` | Stops optional work first |
| Turns its settings into units: "every 2 min for 2 hours" = 60 refreshes | Adds it up, says if it fits, learns the real cost |
| Keeps the data it fetches (a cache) | Says when a refresh is worth it |
| Shows the cost lines and warnings | Writes them, number first |

Steward never reads your app's settings, so it works the same in every app.

*Why the name?* In a castle, the steward kept the provisions and decided how they were shared out.

## Install

```xml
<dependency>
  <groupId>io.github.clockworkcastle</groupId>
  <artifactId>steward</artifactId>
  <version>0.1.0</version>
</dependency>
```

Not on Maven Central yet: clone this repo, check out the `v0.1.0` tag and run `mvn install` first.

In a Spring Boot app you then have a `Steward` bean. Two steps set it up.

## Set up

### 1. Declare an allowance

One bean per API (or other limited resource):

```java
@Component
class ScoresAllowance implements Allowance {
    public String resource() { return "scores-api"; }
    public String label()    { return "Football Scores API"; }
    public long limit()      { return 1000; }                  // a day
    public Period period()   { return Period.DAY; }            // starts again at midnight UTC
    public long reserve()    { return 50; }                    // only essential work may spend these
    public Headers headers() { return Headers.X_RATELIMIT; }   // where its answers say what's left
}
```

`headers()` says where the API's answers report what's left:

| Declare | The API sends |
|---|---|
| `Headers.X_RATELIMIT` | `X-RateLimit-Remaining`, `-Limit`, `-Reset` |
| `Headers.IETF_STRUCTURED` | `RateLimit: "default";r=15;t=23` (the IETF's current draft) |
| `Headers.IETF` | `RateLimit-Remaining`, `-Limit`, `-Reset` (earlier drafts) |
| `Headers.left("x-calls-left").withCost("x-call-cost")` | its own names |
| `Headers.NONE` (default) | nothing: Steward counts each call |

Name the headers for the **day's or month's** allowance, not a per-minute limit's.

### 2. Guard your HTTP client

Once. Every request is then checked before it's sent, and every answer is read after:

```java
RestClient scores = restClientBuilder
        .requestInterceptor(new StewardGuard(steward, "scores-api", 1))   // 1 call each
        .build();

scores.get().uri("/fixtures/{league}", "PL").retrieve().body(Fixtures.class);   // checked, sent, counted
```

Another kind of client? Wrap the call: `steward.spend("scores-api", 1, () -> client.fixtures("PL"))`.

A refused call throws `Steward.Refused` before anything is sent. In Spring MVC, turn it into a `503` with an
`@ExceptionHandler`:

```
1 calls needed, 0 left (50 kept spare) until it resets
```

### Without Spring Boot

```java
AllowanceRepository saved = new AllowanceRepository(JdbcClient.create(dataSource));   // any database
saved.createTable();
Steward steward = new Steward(List.of(new ScoresAllowance()), saved);
```

## Configuration

**Each allowance** (methods on its bean; only `resource`, `limit` and `period` are required):

| Method | What it sets | Default |
|---|---|---|
| `resource()` | its name, used everywhere else | required |
| `label()`, `unit()` | how it's shown: "Football Scores API", "calls" or "credits" | the name; "calls" |
| `limit()`, `period()` | how many, and how often it starts again (`DAY`, `MONTH`) | required |
| `reserve()` | kept spare: only essential work may spend it | 0 |
| `optionalFloor()` | optional work stops below this share of the limit | 0.3 (30%) |
| `headers()` | where its answers say what's left | none: Steward counts |
| `charges()` | which answers cost, when its headers don't say ([How calls are counted](#how-calls-are-counted)) | every answer |
| `pace()` | a rate limit too ([Rate limits](#rate-limits)) | none |
| `usage()` | how to ask the API's own count, if it has a usage endpoint | none |

**The app** (`application.yaml`):

| Property | What it does | Default |
|---|---|---|
| `steward.store` | `database` or `memory` ([Storage](#storage)) | the database, if there is one |
| `steward.create-tables` | `false`: your migrations make its tables | `true` |
| `steward.catch-up-on-start` | ask each API's `usage()` at start-up; `false` in tests | `true` |

## Usage

### Priorities

| Priority | Goes while | Football example |
|---|---|---|
| `ESSENTIAL` | anything's left, the reserve too | the live score of the match you're watching |
| `NORMAL` (default) | more than the reserve is left | this week's fixtures |
| `OPTIONAL` | more than 30% is left | last season's results, as a one-off backfill |

```java
Steward.at(Priority.ESSENTIAL, () -> scores.get().uri("/matches/{id}/live", id).retrieve().body(Live.class));
Steward.at(Priority.OPTIONAL, () -> loadLastSeason("PL"));
```

Every guarded call inside counts at that priority.

### What's left

```java
Steward.Now now = steward.now("scores-api");
now.left();        // 588
now.spent();       // 412
now.available();   // 538: left less the reserve
now.resetsAt();    // 2026-12-05T00:00:00Z
now.fromApi();     // true: "left" is the API's own count

steward.all();     // every allowance, for a settings page
steward.estimate("scores-api", 12).text();   // "12 calls · 538 left"
```

### Actions and cost lines

Name what your app does, once, with what it costs:

```java
static final Action FIXTURES   = Action.of("scores-api", "fixtures", Cost.each(1));    // 1 per competition
static final Action LAST_SEASON = Action.of("scores-api", "last season", Cost.each(1))  // 1 per page of results
        .ranged().at(Priority.OPTIONAL);                                              // up to that many
static final Action LIVE_MATCH = Action.of("scores-api", "live match", Cost.each(2))   // 2 per refresh: score, stats
        .stepByStep();
```

| | |
|---|---|
| `Cost.fixed(2)`, `Cost.each(1)`, `Cost.each(1).plus(2)` | 2 calls; 1 per unit; 2 plus 1 per unit |
| `.ranged()` | the units are the most: "up to 40 calls" |
| all-or-nothing (default) | refused before it starts unless its most fits |
| `.stepByStep()` | each call checked; stops when the next won't fit |

**Its cost line**, to show before a button spends anything:

```java
steward.estimate(FIXTURES, 5, null).text();               // "5 calls · 902 left"
steward.estimate(LAST_SEASON, 40, null).text();           // "up to 40 calls · 652 left" (optional: above 30%)
steward.estimate(LIVE_MATCH, 60, "every 2 min").text();   // "about 132 calls · 902 left"
```

**How many more fit**, e.g. "you can watch about 6 more matches today":

```java
steward.room(LIVE_MATCH, 60, "every 2 min").text();       // "about 6 more (132 calls each, 902 left)"
steward.room(LIVE_MATCH, 60, "every 2 min").times();      // 6
```

**Run it**, and every call inside counts towards the run:

```java
Steward.Ran<Match> ran = steward.run(LIVE_MATCH, 60, "every 2 min", () -> followMatch(id));
ran.spent();     // 129
ran.stopped();   // null, or "Stopped: 1 calls needed, 0 left (50 kept spare) until it resets"
```

### Learnt costs

Some work can't be costed in advance. A live match is 2 calls a refresh, but each goal, card or substitution needs
another, and nobody knows how many there will be. So Steward **learns**:

1. Each finished run is recorded with what it really spent, under its settings ("every 2 min"). Settings are yours,
   named as you like: different settings, different records.
2. Until there are 3 runs under those settings, the cost is the declared one: 2 × 60 = 120.
3. From the 3rd run on, it's the **average of the last 10**: "about 132 calls".

**A learnt cost is an estimate, never a promise.** A busy match costs more than the average, a quiet one less. The
calls *left* are exact (the API's own count); what work *will* cost is not. That's why the lines say "about", and
why the reserve exists. Learning only changes estimates: it never changes a limit, the reserve or your settings.

Work whose cost is known before it starts (5 competitions = 5 calls) doesn't need learning: give it its exact
units.

### Plans

Add actions up before they run:

```java
steward.plan("scores-api")
        .add(FIXTURES, 5).add(LAST_SEASON, 40)
        .add(LIVE_MATCH, 60, "every 2 min").add(LIVE_MATCH, 60, "every 2 min")
        .total().text();   // "309 calls · fits · 593 to spare"
```

### Caching

**Your app keeps the data; Steward decides whether to spend on fresh data.** The cheapest call is the one you
don't make: keep what you fetch, and refresh it when the allowance can spare it.

**Where to keep it** (Steward works with any of these):

| | Survives a restart | Notes |
|---|---|---|
| Spring's `@Cacheable`, in memory (default, or Caffeine) | No | One annotation on a method |
| `@Cacheable` with Redis | Yes | A separate server to run |
| Your own database tables | Yes | Works offline; you write the save and load |

`@Cacheable` goes on a method: the next call with the same arguments gets the remembered answer, so no API call.

```java
@Cacheable("fixtures")
public Fixtures fixtures(String league) {
    return scores.get().uri("/fixtures/{league}", league).retrieve().body(Fixtures.class);   // guarded: counted
}
```

**When to refresh** is Steward's part. Ask before spending on optional work:

```java
Steward.Affordable a = steward.affordable("scores-api", 40, Priority.OPTIONAL);
if (a.yes()) loadLastSeason("PL");                // plenty left: go ahead
if (a.useItOrLoseIt()) refreshSquads();           // lots unused, and the reset is near
```

### Beyond HTTP APIs

Anything with a limit and a period fits: a hosted database's row reads, an AI model's tokens a month, emails a day,
CI minutes, even money ("£5 a month", in pence). Declare it with its unit, and spend through Steward around the work.

**Example: a free hosted database** that allows 50,000 row reads a day:

```java
@Component
class DatabaseAllowance implements Allowance {
    public String resource() { return "football-db"; }
    public String label()  { return "Hosted database"; }
    public String unit()   { return "reads"; }
    public long limit()    { return 50_000; }
    public Period period() { return Period.DAY; }
}
```

Wrap the queries. The cost can come from the answer: here, the rows read.

```java
List<Result> results = steward.spend("football-db", 100, () -> repo.results(team), List::size);
```

Or **guard the method itself** with `@Spends`: every call is checked and counted, as the HTTP guard does. It works
on any Spring bean's method (a repository, an email sender, an AI client); a call that throws spends nothing:

```java
@Spends(resource = "football-db", cost = 1, priority = Priority.OPTIONAL)
public List<Result> lastSeason(String league) { ... }
```

Priorities, actions, learnt costs and caching all work the same.

**Other apps it suits:**

| App | Limited resource | Essential | Optional |
|---|---|---|---|
| Train times | a timetable API's calls a day | departures from the station you're at | tomorrow's timetables |
| Weather alerts | a forecast API's calls a day | a severe-weather check | the 10-day forecast |
| AI assistant | an AI model's tokens a month | answering the user | summarising old notes |
| Newsletter | emails a day | password resets | the weekly digest |

## How calls are counted

If the API says what a call cost (in its headers), Steward uses that. If not, every answer counts as the declared
cost, unless you say which answers are free:

```java
public Charges charges() { return Charges.NOT_FOR_EMPTY; }
```

| `charges()` | Free |
|---|---|
| `ALWAYS` (default) | nothing |
| `NOT_FOR_ERRORS` | errors (4xx, 5xx) |
| `NOT_FOR_EMPTY` | empty answers (204, or no body) |
| `ONLY_WITH_DATA` | errors and empty answers |

When only your app can tell, count from the answer:

```java
steward.spend("scores-api", 1, () -> client.results(team), r -> r.isEmpty() ? 0 : 1);
```

A `429 Too Many Requests` never counts: the call was refused, not used.

## Rate limits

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
Resilience4j beside Steward. Protecting **your own** server from floods of requests is a gateway's job.

## Warnings

Steward compares its own count with what the API says. When something doesn't add up, it adds a **warning**: a
sentence for a person, saying what looks wrong. Warnings never block a call; they're there so you can fix the cause.

**Where to see them:** `steward.now("scores-api").warnings()`, `/actuator/steward`, the `steward.warnings` meter,
and in an app on [Quartermaster](https://github.com/clockworkcastle/quartermaster), under each API's usage bar.

A warning that starts "Possibly" is a guess from a pattern Steward has seen a few times; the others are what the
API said.

| Warning | Usually means | What to do |
|---|---|---|
| "The API says its limit is 500; declared 1000." | the declared limit is wrong | fix `limit()` |
| "Possibly calls cost about 2 calls each lately, not 1 as declared." | the declared cost is wrong | fix the cost in the guard or action |
| "Possibly something else is using this key: …" | another program shares the key | give each program its own key |
| "No usage headers read in the last 20 answers: …" | `headers()` names the wrong ones | check the API's docs, fix `headers()` |
| "Possibly these headers are a rate limit's, not the allowance: …" | they're per-minute headers | name the day's or month's headers |
| "Not checked since the restart: …" | kept in memory, waiting for the API's count | nothing: it clears on the next answer |

## Storage

Steward keeps its count **in your database** by default, or **in memory**:

```yaml
steward:
  store: memory   # or database; default: the database if there is one
```

**In memory**, a restart forgets what was spent:

- Steward catches up from the API's next answer.
- Until then, optional work waits. Normal and essential work go on.
- If the API has a usage endpoint, `usage()` lets it catch up at start-up:

```java
public Count usage() {
    Usage u = usageClient.get().uri("/usage").retrieve().body(Usage.class);   // not through the guard
    return new Count(u.left(), u.limit(), u.resetsAt());
}
```

An API that says nothing at all is safest in the database.

### Its tables

Two tables: `steward_allowance` (one row per allowance) and `steward_run` (what each run of an action cost, for
learnt costs). They're in `steward/schema.sql`, in the jar.

**Steward makes them itself** at start-up, if they aren't there. Nothing to do.

Steward is tested on SQLite, and its SQL is plain (no database-specific upserts). The schema uses `TEXT` and
`INTEGER`, which SQLite and PostgreSQL accept. On a database that wants other types (MySQL, Oracle), make the tables
with your own migrations, as below.

### With Flyway or Liquibase

If your app's migrations should be the only thing changing its database, make the tables there instead:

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

## Monitoring

**Metrics:** in an app with Micrometer (Spring Boot's), each allowance becomes meters tagged with its `resource`,
ready for a dashboard and alerts:

| Meter | What it is |
|---|---|
| `steward.left`, `steward.spent`, `steward.limit` | this period |
| `steward.available` (tag `priority`) | what work at each priority may still spend |
| `steward.refused` | calls refused: too little left, or too fast |
| `steward.warnings` | how many warnings there are now |

**An endpoint:** in an app with Spring Boot Actuator, `/actuator/steward` shows every allowance now, and
`/actuator/steward/{resource}` one. It's read-only, and like any Actuator endpoint it's only served once you expose
it:

```yaml
management:
  endpoints:
    web:
      exposure:
        include: steward
```

## Testing

In your app's tests, use memory and turn the start-up check off, so no real API is called:

```yaml
steward:
  store: memory
  catch-up-on-start: false
```

Or build one by hand, with a fixed clock:

```java
Steward steward = new Steward(List.of(new ScoresAllowance()), new MemoryAllowanceStore(),
        Clock.fixed(tenAm, ZoneOffset.UTC));
steward.said("scores-api", 52L, 1000L, null);   // as if the API said 52 left
```

## Example projects

| Project | Uses Steward for |
|---|---|
| [Quartermaster](https://github.com/clockworkcastle/quartermaster) | A base for local Spring Boot apps: brings Steward to every app built on it, with `GET /api/allowances` |
| [Sports Betting Assistant](https://github.com/Freid001/sports-betting-assistant) | Two free tiers (500 credits a month, 1,000 calls a day): bet-window odds first, live matches' costs learnt |

Using Steward? Open a pull request to add your project.

## Build

```
mvn install
```

Rules: `CLAUDE.md`. What it must do: `openspec/specs/`. MIT licence.
