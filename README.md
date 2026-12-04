<h1><img src="docs/logo.svg" alt="Steward" height="96"></h1>

*Keeps the provisions and decides how they're shared out.* Part of [Clockwork Castle](https://github.com/clockworkcastle).

**This Java library manages your app's resources and priorities on strictly limited APIs, databases, AI tokens
and more, so the work that matters goes first.**

**Contents:** [Why Steward](#why-steward) · [Install](#install) · [Set up](#set-up) ·
[Configuration](#configuration) · [Usage](#usage) ·
[How calls are counted](#how-calls-are-counted) · [Rate limits](#rate-limits) · [Warnings](#warnings) ·
[Limitations](#limitations) · [Storage](#storage) · [Monitoring](#monitoring) · [Testing](#testing) · [Example projects](#example-projects)

The examples use one made-up football API, introduced in [Why Steward](#why-steward).

---

## Why Steward

### The problem

Your app uses an API with a free allowance, say 1,000 calls a day. The API answers calls in the order they come. So
a background job can use up the day, and then the call you actually needed fails.

#### Example: a football API

Every example in these docs is one football app using a made-up **Football Scores API**: 1,000 calls a day, free. Its answers
carry `X-RateLimit-*` headers saying what's left.

| Endpoint | Gives | Costs | The app keeps it |
|---|---|---|---|
| `GET /fixtures/{league}` | this week's fixtures | 1 call | in a cache, for an hour |
| `GET /results/{league}?season=&page=` | a season's results, a page at a time | 1 call a page | in its own table: a past season never changes |
| `GET /teams/{id}/squad` | a team's players | 1 call | in a cache, for a week |
| `GET /matches/{id}/live` | a live match's score and minute | 1 call | not kept: it's live |
| `GET /matches/{id}/stats` | a live match's stats | 1 call | not kept |
| `GET /matches/{id}/events/{n}` | a goal, card or substitution's details | 1 call each | not kept |
| `GET /usage` | calls left today | free | Steward reads it |

Following a live match refreshes `/live` and `/stats` every 2 minutes: 2 calls a refresh, plus 1 for each goal, card
or substitution.

Here, the call that fails would be the live score of the match you're watching, because a background job fetching
last season's results used up the day first.

### What Steward does

Steward sits in your app, between your code and the API, and decides what the allowance is spent on:

- **Before each call**, it checks there's enough left. If not, it refuses the call and says why. Nothing is sent.
- **Important work goes first.** Some calls are kept spare for essential work, and optional work stops first.
- **After each call**, it reads what the API says is left. The API's count always wins.
- **Before you start something**, it estimates the cost: "following a match costs about 132 calls, 6 more fit today".

One call, from your code to the API and back:

```mermaid
sequenceDiagram
    participant App as Your code
    participant S as Steward
    participant API as Football Scores API
    App->>S: GET /matches/42/live (essential)
    S->>S: enough left at this priority?
    alt yes
        S->>API: the request
        API-->>S: the answer + X-RateLimit-Remaining: 587
        S->>S: keep 587 (the API's own count)
        S-->>App: the answer
    else no
        S-->>App: Steward.Refused: "1 calls needed, 0 left until it resets"
    end
```

It's small: one jar, Spring only, and two tables in your database (or none: it can keep its count in memory).

### What it isn't

It doesn't protect **your** server from too many requests (that's a gateway's job), and it doesn't share one
allowance between several machines.

It isn't a rate limiter either. [Bucket4j](https://github.com/bucket4j/bucket4j) limits how fast *you* let calls
through, by rules you set, and can share them across machines (Redis, a database): use it for that. Steward is a
lightweight library for a quota **someone else controls**: an API's free tier, a hosted database's reads, an AI
model's tokens. It takes the provider's own count, keeps some back for what matters, and tells you what's left and
what your next job will cost.

*Why the name?* In a castle, the steward kept the provisions and decided how they were shared out.

## Install

```xml
<dependency>
  <groupId>io.github.clockworkcastle</groupId>
  <artifactId>steward</artifactId>
  <version>0.2.0</version>
</dependency>
```

In a Spring Boot app you then have a `Steward` bean. Using [Quartermaster](https://github.com/clockworkcastle/quartermaster)?
Steward is already included.

### Build from source

Not on Maven Central yet: clone this repo, check out the `v0.2.0` tag and build it into your local Maven repository:

```
mvn install
```

## Set up

Three steps: tell Steward about the API's allowance, connect your HTTP client, and handle the odd refused call.
For anything that isn't a `RestClient` (another client, a database, an AI model), see [Other clients](#other-clients)
below. Every option is in [Configuration](#configuration).

### 1. Declare an allowance

One bean per API:

```java
@Component
class ScoresAllowance implements Allowance {
    public String resource() { return "scores-api"; }          // its name, used everywhere else
    public String label()    { return "Football Scores API"; }
    public long limit()      { return 1000; }                  // a day: the fallback until the API says its own
    public Period period()   { return Period.DAY; }            // starts again at midnight UTC
    public long reserve()    { return 50; }                    // only essential work may spend these
    public Headers headers() { return Headers.X_RATELIMIT; }   // where its answers say what's left
}
```

**`headers()`:** many APIs say in every answer how many calls you have left, in its HTTP headers. Steward reads
them, so its count matches the API's. There are two common sets of names:

- `X-RateLimit-*`: a convention many APIs follow (GitHub's API, for one). Not a formal standard.
- `RateLimit`: the IETF's standard for the same thing, still a draft.

Check your API's documentation for which it sends:

| Declare | The API sends |
|---|---|
| `Headers.X_RATELIMIT` | `X-RateLimit-Remaining`, `-Limit`, `-Reset` |
| `Headers.IETF_STRUCTURED` | `RateLimit: "default";r=15;t=23` (the IETF draft's current form) |
| `Headers.IETF` | `RateLimit-Remaining`, `-Limit`, `-Reset` (the draft's earlier form) |
| `Headers.left("x-calls-left").withCost("x-call-cost")` | its own names |
| `Headers.left("x-requests-remaining").withUsed("x-requests-used")` | what's left and used, not the limit: the limit is the two added up (The Odds API) |
| `Headers.NONE` (default) | nothing: Steward counts each call itself |

Name the headers for the **day's or month's** allowance, not a per-minute limit's ([Rate limits](#rate-limits)).

### 2. Connect your HTTP client

Steward watches the calls **your app makes** to the API (not calls coming in to your app). Add it to your
`RestClient` once; every request is then checked before it's sent, and every answer is read after:

```java
RestClient scores = restClientBuilder
        .requestInterceptor(new AllowanceInterceptor(steward, "scores-api", 1))   // 1 call each
        .build();

scores.get().uri("/fixtures/{league}", "PL").retrieve().body(Fixtures.class);   // checked, sent, counted
```

Not using `RestClient`? See [Other clients](#other-clients). (Steward 0.1 called this
`StewardGuard`; that name still works until 1.0.)

### 3. Handle a refused call

A refused call throws `Steward.Refused` (an `IllegalStateException`) where your code made the call, before anything
is sent. Its message says why, and `retryAfter()` says when it could go (the reset, or the next free slot):

```
1 calls needed, 0 left (50 kept spare) until it resets
```

- **In a web request**, nothing to write: Steward answers `503 Service Unavailable`, with the reason as a Problem
  Detail (RFC 9457) and a `Retry-After`, so the page can show it:

  ```
  HTTP/1.1 503 Service Unavailable
  Retry-After: 3600
  Content-Type: application/problem+json

  {"type": "about:blank", "title": "Service Unavailable", "status": 503, "detail": "1 calls needed, 0 left (50 kept spare) until it resets"}
  ```

  It's a standard `@RestControllerAdvice` that Steward adds in web apps only, after your own: a handler of yours
  for `Steward.Refused` (or `IllegalStateException`) wins.
- **In a background job**, catch it, and log it or try again after `retryAfter()`.

### Other clients

For a client Steward can't plug into (a vendor's SDK, `WebClient`), wrap each call:

```java
Fixtures f = steward.spend("scores-api", 1, () -> sdk.fixtures("PL"));   // GET /fixtures/PL: checked, run, counted
```

### Any method: @Spends

Or put `@Spends` on a Spring bean's method: every call is checked and counted, as the HTTP client is. It works on a
repository, an email sender, an AI client. A call that throws spends nothing:

```java
@Spends(resource = "scores-api", cost = 1)
public Fixtures fixtures(String league) { ... }
```

### Databases, AI tokens and more

Anything with a limit and a period fits: a hosted database's row reads, an AI model's tokens a month, emails a day,
CI minutes, even money ("£5 a month", in pence). Declare it with its unit. Here, a free hosted database that allows
50,000 row reads a day:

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

The cost can come from the answer: here, the rows read (at most 100 checked before it runs).

```java
List<Result> results = steward.spend("football-db", 100, () -> repo.results(team), List::size);
```

Priorities, actions, learnt costs and caching all work the same as for an API.

### Without Spring Boot

Build a `Steward` yourself:

```java
AllowanceRepository saved = new AllowanceRepository(JdbcClient.create(dataSource));   // any database
saved.createTable();
Steward steward = new Steward(List.of(new ScoresAllowance()), saved);
```

## Configuration

### Each allowance

An allowance is a bean: a class of yours that implements the `Allowance` interface and overrides the methods it
needs (there's no builder). Only `resource`, `limit` and `period` are required; the rest have defaults. Here's the
Football Scores API with every method, so you can see them all; in practice you'd leave out the ones at their default
(marked):

```java
@Component
class ScoresAllowance implements Allowance {

    private final RestClient usageClient;   // a plain client, without the interceptor: the usage check isn't a call

    ScoresAllowance(RestClient.Builder builder) {
        this.usageClient = builder.baseUrl("https://api.football-scores.example").build();
    }

    public String resource()       { return "scores-api"; }              // required: its name everywhere else
    public String label()          { return "Football Scores API"; }     // default: the name
    public String unit()           { return "calls"; }                   // default
    public long limit()            { return 1000; }                      // required: the fallback until the API says its own
    public Period period()         { return Period.DAY; }                // required: DAY or MONTH
    public long reserve()          { return 50; }                        // default 0: kept for essential work
    public double optionalFloor()  { return 0.3; }                       // default: optional work stops below 30%
    public Headers headers()       { return Headers.X_RATELIMIT; }       // default NONE: Steward counts
    public Charges charges()       { return Charges.NOT_FOR_ERRORS; }    // default ALWAYS: errors are free here
    public Pace pace()             { return Pace.perMinute(10); }        // default NONE: a speed limit too
    public Duration recheckAfter() { return Duration.ofMinutes(15); }    // default
    public long usageCost()        { return 0; }                         // default: GET /usage is free

    public boolean usedUp(int status, Long retryAfterSeconds) {         // default: a 429 with a long Retry-After
        return status == 429 && retryAfterSeconds != null && retryAfterSeconds > 60;
    }

    public Count usage() {                                               // default: none
        Usage u = usageClient.get().uri("/usage").retrieve().body(Usage.class);
        return new Count(u.left(), u.limit(), u.resetsAt());
    }

    record Usage(long left, long limit, Instant resetsAt) { }            // GET /usage's answer
}
```

The same allowance without a class, in `application.yaml` ([below](#in-applicationyaml)), except the usage check
and `usedUp`, which need code:

```yaml
steward:
  allowances:
    scores-api:
      label: Football Scores API
      limit: 1000
      period: day
      reserve: 50
      optional-floor: 0.3
      headers: x-ratelimit
      charges: not-for-errors
      pace: 10/minute
      recheck-after: 15m
```

What each one does:

| Override | What it sets | Default |
|---|---|---|
| `resource()` | its name, used everywhere else | required |
| `label()`, `unit()` | how it's shown: "Football Scores API", "calls" or "credits" | the name; "calls" |
| `limit()`, `period()` | how many, and how often it starts again (`DAY`, `MONTH`) | required |
| `reserve()` | kept spare: only essential work may spend it | 0 |
| `optionalFloor()` | optional work stops below this share of the limit | 0.3 (30%) |
| `headers()` | where its answers say what's left | none: Steward counts |
| `charges()` | which answers cost, when its headers don't say ([How calls are counted](#how-calls-are-counted)) | every answer |
| `pace()` | a rate limit too ([Rate limits](#rate-limits)) | none |
| `usage()` | how to ask the API's own count, if it has a usage endpoint ([Storage](#storage)) | none |
| `recheckAfter()` | how old the API's number may get before the usage check is asked again | 15 minutes |
| `usageCost()` | what one usage check costs, counted each time | 0 |
| `usedUp(status, retryAfter)` | which answers mean the API refused a call as used up ([When the API refuses a call](#when-the-api-refuses-a-call)) | a 429 with `Retry-After` over a minute |

### In application.yaml

A simple allowance needs no class. Under `steward.allowances`, by its name:

```yaml
steward:
  allowances:
    scores-api:
      label: Football Scores API
      limit: 1000              # the fallback until the API says its own
      period: day              # or month
      reserve: 50
      headers: x-ratelimit     # or ietf, ietf-structured, none
      pace: 10/minute          # or 2/second; optional
```

Also: `unit`, `optional-floor`, `charges` (`not-for-errors` and so on), `recheck-after` (`5m`), and its own header
names instead of `headers`: `left-header`, `limit-header`, `used-header`, `cost-header`. A usage check needs code,
so an allowance with one is a bean. A name declared both ways stops the app at start-up.

### The app

In `application.yaml`:

| Property | What it does | Default |
|---|---|---|
| `steward.store` | `database` or `memory` ([Storage](#storage)) | the database, if there is one |
| `steward.create-tables` | `false`: your own migrations make its tables | `true` |
| `steward.catch-up-on-start` | ask each API's `usage()` at start-up; `false` in tests | `true` |

## Usage

### Priorities

Three priorities say what matters most:

| Priority | Goes while | Football example |
|---|---|---|
| `ESSENTIAL` | anything's left, the reserve too | the live score of the match you're watching |
| `NORMAL` (default) | more than the reserve is left | this week's fixtures |
| `OPTIONAL` | more than 30% is left | last season's results, as a one-off backfill |

With 1,000 a day, 50 kept spare and optional work stopping at 30%, each priority may spend down to its own line:

```mermaid
flowchart LR
    A["1,000 left"] -->|optional work stops at 300| B["300 left"]
    B -->|normal work stops at 50| C["50 left: the reserve"]
    C -->|only essential work| D["0 left"]
```

At 0 Steward stops, even for essential work: it doesn't send calls and wait for the API to refuse them. Some APIs
don't refuse past their free amount; they bill for it. Google Maps Platform, for one, charges per thousand requests
beyond each kind of request's free monthly amount.

Wrap work in `Steward.at(...)`. Every call made inside it, however deep in your code, is checked at that priority.
Calls outside any `Steward.at` are `NORMAL`.

```java
Steward.at(Priority.ESSENTIAL, () -> liveScore(matchId));    // GET /matches/{id}/live: may spend the 50 kept spare
Steward.at(Priority.OPTIONAL, () -> loadLastSeason("PL"));   // GET /results pages: stops once 30% is left
```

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

Name what your app does, once, with what it costs **per unit**. You choose the unit: a competition, a page, a
refresh.

```java
static final Action FIXTURES    = Action.of("scores-api", "fixtures", Cost.each(1));    // 1 per competition
static final Action LAST_SEASON = Action.of("scores-api", "last season", Cost.each(1))  // 1 per page of results
        .ranged().at(Priority.OPTIONAL);                                               // up to that many
static final Action LIVE_MATCH  = Action.of("scores-api", "live match", Cost.each(2))   // 2 per refresh: /live, /stats
        .stepByStep();
```

| | |
|---|---|
| `Cost.fixed(2)`, `Cost.each(1)`, `Cost.each(1).plus(2)` | 2 calls; 1 per unit; 2 plus 1 per unit |
| `.ranged()` | the units are the most: "up to 40 calls" |
| all-or-nothing (default) | refused before it starts unless its most fits |
| `.stepByStep()` | each call checked; stops when the next won't fit |

**Its cost line**, to show before a button spends anything. You pass how many units (here 60 refreshes, spread over
the match, not 60 calls at once), and a **settings label**: any text naming the settings the cost depends on. Steward
keeps learnt costs per label (next section).

```java
int refreshes = 120 / 2;               // a 2-hour match, one refresh every 2 minutes: 60 refreshes (2 calls each)
String settings = "refresh 120 s";     // your label: refreshing every 60 s would cost more, so it's learnt apart

steward.estimate(FIXTURES, 5, null).text();                   // "5 calls · 902 left"
steward.estimate(LAST_SEASON, 40, null).text();               // "up to 40 calls · 652 left" (optional: above 30%)
steward.estimate(LIVE_MATCH, refreshes, settings).text();     // "about 132 calls · 902 left" (learnt)
```

**How many more fit**, e.g. "you can watch about 6 more matches today":

```java
steward.room(LIVE_MATCH, refreshes, settings).text();         // "about 6 more (132 calls each, 902 left)"
steward.room(LIVE_MATCH, refreshes, settings).times();        // 6
```

**Run it**, and every call inside counts towards the run:

```java
Steward.Ran<Match> ran = steward.run(LIVE_MATCH, refreshes, settings, () -> followMatch(id));
ran.spent();     // 129
ran.stopped();   // null, or "Stopped: 1 calls needed, 0 left (50 kept spare) until it resets"
```

### Learnt costs

Some work can't be costed in advance. A live match is 2 calls a refresh (`/live` and `/stats`), but each goal, card
or substitution needs one more (`/events/{n}`), and nobody knows how many there will be. So Steward **learns** from the runs it
has seen under the same settings label:

| | Calls it really made | Estimate for the next match |
|---|---|---|
| Before any match | | **120**: the declared cost, 2 × 60 refreshes |
| Match 1 (9 goals, cards and subs) | 129 | 120: fewer than 3 runs, still the declared cost |
| Match 2 (21) | 141 | 120 |
| Match 3 (6) | 126 | **about 132**: the average of 129, 141 and 126 |
| Match 11 on | | the average of the last 10 matches |

Change the settings (refresh every 60 s, a new label) and it starts again from the declared cost.

For a cautious check ("does a busy match fit?"), `steward.most(LIVE_MATCH, refreshes, settings)` gives the highest of
those runs instead of the average: 141 here.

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
        .add(LIVE_MATCH, refreshes, settings).add(LIVE_MATCH, refreshes, settings)
        .total().text();   // "309 calls · fits · 593 to spare"
```

### Caching

**Your app keeps the data; Steward decides whether to spend on fresh data.** The cheapest call is the one you
don't make: keep what you fetch, and refresh it when the allowance can spare it. In the example, fixtures and squads
go in a cache, and past results in the app's own table (see the example's endpoints at the top).

#### In memory

Spring's `@Cacheable` on a method: the next call with the same arguments gets the remembered answer, so no API call.
Switch caching on once with `@EnableCaching`. Kept in memory by default, so a restart forgets it.

```java
@Cacheable("fixtures")
public Fixtures fixtures(String league) {
    return scores.get().uri("/fixtures/{league}", league).retrieve().body(Fixtures.class);   // counted by Steward
}
```

#### In Redis

The same `@Cacheable` code, kept in a Redis server instead, so it survives a restart and several copies of the app
can share it. Add Spring Boot's Redis starter:

```xml
<dependency>
  <groupId>org.springframework.boot</groupId>
  <artifactId>spring-boot-starter-data-redis</artifactId>
</dependency>
```

and say so in `application.yaml`:

```yaml
spring:
  cache:
    type: redis
    redis:
      time-to-live: 1h      # fixtures are fetched again after an hour
  data:
    redis:
      host: localhost
      port: 6379
```

What's cached must be `Serializable` (or set up a JSON serializer).

#### In your own tables

For data that never changes, such as a past season's results, keep it in the app's own table and only fetch what
isn't there:

```java
public List<Result> results(String league, String season) {
    List<Result> saved = repo.results(league, season);
    if (!saved.isEmpty()) {
        return saved;                                                  // a past season never changes: no call
    }
    List<Result> fetched = Steward.at(Priority.OPTIONAL, () -> fetchAllPages(league, season));   // GET /results...
    repo.save(league, season, fetched);
    return fetched;
}
```

#### When to refresh

Steward's part. Ask before spending on optional work:

```java
Steward.Affordable a = steward.affordable("scores-api", 40, Priority.OPTIONAL);
if (a.yes()) loadLastSeason("PL");                // plenty left: go ahead
if (a.useItOrLoseIt()) refreshSquads();           // lots unused, and the reset is near
```

## How calls are counted

### Where "left" comes from

**If the API sends usage headers** (the example does), every answer says what's left, and Steward reads it for
free. Whatever the API decided to charge for that call (an empty answer, a free endpoint), its own number is what
Steward keeps. So after each call, Steward's count is the API's.

**If it doesn't**, Steward counts each call itself, from the declared cost and `charges()` (below). That's a guess at
how the API counts, and it can drift ([When the count can drift](#when-the-count-can-drift)).

**The usage check** (`usage()`, the example's `GET /usage`) puts it right. Steward asks it at start-up when it
doesn't know, when the API refuses a call, and again when the API's own number is older than `recheckAfter()` (15
minutes), just before it decides something: a call, an estimate, how many more fit, whether optional work is
affordable, a plan. Never while the app is quiet, never for a plain read (`now`, `all`, `available`), and never while
answers keep bringing the API's number. If the API bills past its free amount rather than refusing, make
`recheckAfter()` a minute or two, as long as its usage check is free.

The limit works the same way: the one you declare is the fallback until the API says its own (in its headers, or
its usage check). Buy a bigger plan, and Steward follows the API.

### Which answers cost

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

### When the count can drift

Steward's count is only as good as what it can see. Where the number comes from after each answer:

```mermaid
flowchart TD
    A[An answer comes back] --> B{Usage headers?}
    B -->|yes| C["Keep the API's number<br/>(in sync)"]
    B -->|no| D["Count it ourselves:<br/>declared cost and charges()"]
    D --> E["A guess at how the API counts<br/>(can drift)"]
    E --> F["Put right by the usage check:<br/>asked again when the number is 15 minutes old"]
    F --> C
```

What can put it out of step, and what puts it right:

| What happens | API sends usage headers | API sends none |
|---|---|---|
| The API doesn't charge for some answers (empty, errors, a free endpoint) | in sync: its header says so | drifts, unless `charges()` matches the API's rules |
| A call made without Steward (no interceptor on that client) | put right by the next counted answer | put right by the next usage check |
| Another app uses the same key | put right by the next answer, with a warning | put right by the next usage check |
| The day or month starts again | in sync | Steward starts again at the declared period |
| A restart, count kept in memory | the next answer, or the usage check at start-up | the usage check at start-up |

An API with neither usage headers nor a usage check can only be counted by Steward. Give it the right `charges()`,
and keep its key to this app.

### When the API refuses a call

Sometimes Steward thinks there's room and the API says no: another app used the rest, or the count drifted. Steward
doesn't count the refused call, and puts its count right straight away:

1. from the refusal's usage headers, if it has them;
2. else from the usage check, if there is one;
3. else by sending nothing more until the refusal's `Retry-After`, or the reset.

Which answers mean "used up" is the allowance's to say. By default it's a `429` whose `Retry-After` is more than a
minute away (a shorter one is a [rate limit](#rate-limits)'s). An API that says it differently names it:

```java
public boolean usedUp(int status, Long retryAfterSeconds) { return status == 401; }   // The Odds API's way
```

### A jump in the count

If the API's count falls well beyond what Steward counted since its last answer (more than 10, or 5% of the
limit), Steward warns, and logs it: "The API's count fell 100 more than our 1 call since its last answer: is another
app using this key?" The usual cause is the same key in another program: a laptop and a server, a test script, a
colleague. Give each its own key if the API allows.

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
Resilience4j beside Steward.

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
| "Possibly calls cost about 2 calls each lately, not 1 as declared." | the declared cost is wrong | fix the cost in the client or action |
| "Possibly something else is using this key: …" | another program shares the key | give each program its own key |
| "No usage headers read in the last 20 answers: …" | `headers()` names the wrong ones | check the API's docs, fix `headers()` |
| "Possibly these headers are a rate limit's, not the allowance: …" | they're per-minute headers | name the day's or month's headers |
| "Not checked since the restart: …" | kept in memory, waiting for the API's count | nothing: it clears on the next answer |
| "The API's count fell 100 more than our 1 call since its last answer: …" | another app used some of the allowance | give each program its own key |
| "The API refused a call as its allowance is used up: nothing is sent until …" | the API said no ([When the API refuses a call](#when-the-api-refuses-a-call)) | nothing: it clears at that time |
| "Couldn't read the API's count: its usage check failed, …" | the usage endpoint is down or `usage()` is wrong | check `usage()`; Steward counts on meanwhile |

## Limitations

**Steward only knows what the API tells it.** Two cases where that's not enough:

- **Used up, then upgraded.** If the free allowance runs out and you then buy a bigger plan, Steward has 0 left and
  sends nothing, so no answer comes back with the new numbers. It catches up when the period resets, or sooner if
  the API has a usage check (`usage()`, asked again once its number is 15 minutes old).
- **An API that never says its limit**, in its headers or a usage check. Then the limit you declare is all Steward
  knows. Don't hard-code it: put it in `application.yaml` (`steward.allowances.<name>.limit`) or let your app's
  settings change it, so a user who upgrades can say so.

And by design, it doesn't share one allowance between several machines, or protect your own server from callers.

## Storage

Where Steward keeps its count of what's been spent. Pick one with `steward.store`; the default is your database if
the app has one, else memory.

### In your database

```yaml
steward:
  store: database
```

The count survives a restart. Steward makes its two tables itself at start-up, if they aren't there:
`steward_allowance` (one row per allowance) and `steward_run` (what each run of an action cost, for learnt costs).
They're in `steward/schema.sql`, in the jar.

Its SQL is plain (no database-specific upserts) and it's tested on SQLite. The schema uses `TEXT` and `INTEGER`,
which SQLite and PostgreSQL accept. On a database that wants other types (MySQL, Oracle), make the tables with your
own migrations (below).

### In memory

```yaml
steward:
  store: memory
```

Nothing to set up, but a restart forgets what was spent:

- Steward catches up from the API's next answer.
- Until then, optional work waits. Normal and essential work go on.
- If the API has a usage endpoint (the example's `GET /usage`), `usage()` lets it catch up at start-up:

```java
public Count usage() {
    Usage u = usageClient.get().uri("/usage").retrieve().body(Usage.class);   // not through Steward
    return new Count(u.left(), u.limit(), u.resetsAt());
}
```

An API that says nothing about what's left is safest in the database.

### Somewhere else

Redis, a file, another service: implement `AllowanceStore` (read and write a row per allowance, record and read
runs) and make it a bean. `MemoryAllowanceStore` is a short example to start from.

### Your own migrations (Flyway, Liquibase)

Steward doesn't use Flyway or Liquibase: it makes its tables itself. This is only for an app whose own migrations
must be the only thing that changes its database:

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

## Monitoring

### Metrics

In an app with Micrometer (Spring Boot's), each allowance becomes meters tagged with its `resource`, ready for a
dashboard and alerts:

| Meter | What it is |
|---|---|
| `steward.left`, `steward.spent`, `steward.limit` | this period |
| `steward.available` (tag `priority`) | what work at each priority may still spend |
| `steward.refused` | calls refused: too little left, or too fast |
| `steward.warnings` | how many warnings there are now |

### Actuator endpoint

In an app with Spring Boot Actuator, `/actuator/steward` shows every allowance now, and `/actuator/steward/{resource}`
one. It's read-only, and like any Actuator endpoint it's only served once you expose it:

```yaml
management:
  endpoints:
    web:
      exposure:
        include: steward
```

## Testing

In your app's tests, keep the count in memory and turn the start-up check off, so no real API is called:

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
| [Sports Betting Assistant](https://github.com/Freid001/sports-betting-assistant) | Two free tiers (500 credits a month, 1,000 calls a day): bet-window odds first, live matches' costs learnt |

Using Steward? Open a pull request to add your project.

---

Rules: `CLAUDE.md`. What it must do: `openspec/specs/`. MIT licence.
