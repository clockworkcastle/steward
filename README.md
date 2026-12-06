<h1><img src="docs/logo.svg" alt="Steward" height="96"></h1>

*In a castle, the steward keeps the provisions and decides how they're shared out.* Steward is part of [Clockwork Castle](https://github.com/clockworkcastle).

**Start:** [Install](#install) · [Set up](#set-up)<br>
**Guide:** [Usage](#usage) · [How calls are counted](#how-calls-are-counted) ·
[Rate limits](#rate-limits) · [Storage](#storage) · [Monitoring](#monitoring) · [Testing](#testing)<br>
**Reference:** [Configuration](#configuration) · [Warnings](#warnings) · [Limitations](#limitations) ·
[Example projects](#example-projects)

### Overview

#### What it is

Steward is a lightweight Java library for managing the usage of strictly limited resources. Use it to:

- Stay within a free API tier, often restricted to a small number of requests a day or a month.
- Keep a free database plan within its limit on reads and writes.
- Cap AI token usage at a monthly allowance, or a budget you set.
- Stop a billed service before you start paying, or before it gets too expensive.

#### What it isn't

Steward doesn't replace a gateway or a rate limiter. It won't:

- Protect your own API from too many requests. Use a gateway, such as
  [Spring Cloud Gateway](https://spring.io/projects/spring-cloud-gateway).
- Handle bursts or complex speed limits. Use a rate limiter, such as [Bucket4j](https://github.com/bucket4j/bucket4j).

### Features

- **[Priorities](#priorities)** – less important work stops first when a limit runs low.
- **[Allowance tracking](#allowance-tracking)** – what's spent and left, in sync with the provider's own count.
- **[Estimates](#estimates)** – what work will cost before it runs, and whether it fits.
- **[Ask first](#ask-first)** – checks with the person, and offers a smaller job if the whole won't fit.
- **[What work calls](#what-work-calls)** – the calls behind a cost, which are due now, and in what order.
- **[Usage level](#usage-level)** – Low, Medium or High: how many runs of a piece of work the allowance covers.
- **[Pooled allowances](#pooled-allowances)** – one key for everyone: who used what, a ceiling per person, and
  started work keeping its credits.
- **[Learnt costs](#learnt-costs)** – estimates improve from real runs.
- **[Spare capacity](#spare-capacity)** – background work uses what would otherwise go unused.
- **[Caching](#caching)** – a cached answer uses none of the limit.

### How it works

On every call:

1. **Check** – is there enough left at the call's priority? It asks the usage check first if the resource's count is
   old, and refuses the call, saying why, if not.
2. **Wait** – for a free slot, if the resource also has a speed limit.
3. **Send** – the request, untouched.
4. **Count** – from the answer: the resource's own count, or the declared cost. A refused call isn't counted, and
   anything that doesn't add up becomes a warning.

When a limit runs low, less important work stops first: optional work at 30% left (configurable), then normal work at
the reserve. Essential work may spend everything.

One call, from your code to the API and back:

```mermaid
sequenceDiagram
    participant App as Your code
    participant S as Steward
    participant API as The API
    App->>S: a call (essential)
    S->>S: enough left at this priority?
    alt yes
        S->>API: the request
        API-->>S: the answer + X-RateLimit-Remaining: 587
        S->>S: keep 587 (the API's own count)
        S-->>App: the answer
    else no
        S-->>App: Steward.Refused: "1 call needed, 0 left until it resets"
    end
```

The whole picture: what's in Steward around that call, and where each part shows up.

```mermaid
flowchart LR
    subgraph App["Your app"]
        Work["Your work<br/>actions and runs"]
        Screens["Your screens<br/>costs, offers, usage"]
    end
    subgraph S["Steward"]
        Guard["Guard<br/>every call checked and counted"]
        Allow["Allowances<br/>limit, reserve, priorities, shares"]
        Before["Before work<br/>estimates, offers, What Fits, breakdowns"]
        After["After work<br/>learnt costs, history"]
        Watch["Watching<br/>warnings, forecast, usage level"]
    end
    API["The API"]
    Store[("Your database<br/>Steward's tables")]
    Ops["Metrics and<br/>/actuator/steward"]
    Work --> Guard --> API
    API -- "the answer and its own count" --> Guard
    Guard --> Allow
    Work --> Before
    Before --> Screens
    Guard --> After
    Allow --- Store
    After --- Store
    Allow --> Watch
    After --> Watch
    Watch --> Screens
    Watch --> Ops
```

- **Guard** – every call through your HTTP client (or `@Spends`, or `spend`) is checked before it's sent and counted
  from the answer ([Set up](#set-up)).
- **Allowances** – what each API gives, what's kept spare, which work stops first, and in a pooled allowance each
  person's share ([Priorities](#priorities), [Pooled allowances](#pooled-allowances)).
- **Before work** – what it will cost, whether it fits, what to offer the person, and which calls it's made of
  ([Estimates](#estimates), [Ask first](#ask-first), [What work calls](#what-work-calls)).
- **After work** – what runs really cost, and each period as it ended ([Learnt costs](#learnt-costs)).
- **Watching** – what doesn't add up, whether it'll last, and how heavy your settings are ([Warnings](#warnings),
  [Usage level](#usage-level)), for your screens, your metrics and Actuator ([Monitoring](#monitoring)).

### Example

Every example in these docs is one football app calling an external API: a made-up **Football Scores API**, free for
1,000 calls a day.

- **Its answers** carry `X-RateLimit-*` headers saying what's left.
- **Football is only there for concrete numbers.** Swap in your own API (weather, maps, an AI model) and everything
  works the same.

| Endpoint | Gives | Costs |
|---|---|---|
| `GET /fixtures/{league}` | this week's fixtures | 1 call |
| `GET /results/{league}?season=&page=` | a season's results, a page at a time | 1 call a page |
| `GET /teams/{id}/squad` | a team's players | 1 call |
| `GET /matches/{id}/live` | a live match's score and minute | 1 call |
| `GET /matches/{id}/stats` | a live match's stats | 1 call |
| `GET /matches/{id}/events/{n}` | a goal, card or substitution's details | 1 call each |
| `GET /usage` | calls left today | free |

---

## Install

Steward is one jar, and needs only Java 25.

### From Maven Central

Not yet: Steward isn't on Maven Central. Once it is, this will be all you need:

```xml
<dependency>
  <groupId>io.github.clockworkcastle</groupId>
  <artifactId>steward</artifactId>
  <version>0.6.0</version>
</dependency>
```

### From source

1. **Clone** – this repo, and check out the `v0.6.0` tag.
2. **Build** – into your local Maven repository:

   ```
   mvn install
   ```

3. **Add** – it to your app, as above.

Then [set it up](#set-up): next, [declare an allowance](#declare-an-allowance) for each API.

## Set up

Three steps, using the football app from [Example](#example). In a Spring Boot app, adding the jar gives you a
`Steward` bean (with its tables made in your database, or kept in memory if there isn't one): ask for it in a
constructor, like any other bean.

1. **[Declare an allowance](#declare-an-allowance)** – tell Steward about the API's limit.
2. **[Connect your HTTP client](#connect-your-http-client)** – every call is then checked and counted.
3. **[Handle a refused call](#handle-a-refused-call)** – what your app does when there isn't enough left.

For anything that isn't a `RestClient` (another client, a database, an AI model), see [Other clients](#other-clients).
Not using Spring? See [Without Spring](#without-spring). Every option is in [Configuration](#configuration).

### Declare an allowance

One per API: its name, its limit and how often the limit starts again. Declare it in `application.yaml` or as a
class, whichever you prefer; both give the same allowance.

#### In application.yaml

The simplest way, with no code (Spring Boot only):

```yaml
steward:
  allowances:
    scores-api:                  # its name, used everywhere else
      label: Football Scores API
      limit: 1000                # a day: the fallback until the API says its own
      period: day                # starts again at midnight UTC
      reserve: 50                # only essential work may spend these
      headers: x-ratelimit       # where its answers say what's left
```

#### As a class

The same allowance as a bean. Use a class when an option needs code: a usage check that asks the API what's left,
or `usedUp` ([Configuration](#configuration)), or [without Spring](#without-spring):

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

Declaring the same name both ways stops the app at start-up. Every option, both ways, is in
[Configuration](#configuration).

#### Usage headers

Many APIs say in every answer how much is left, in its HTTP headers. Steward reads them, so its count matches the
API's. Check your API's documentation for which it sends:

- **`Headers.X_RATELIMIT`** – `X-RateLimit-Remaining`, `-Limit`, `-Reset`. A convention many APIs follow (GitHub's,
  for one), not a formal standard.
- **`Headers.IETF_STRUCTURED`** – `RateLimit: "default";r=15;t=23`, the IETF's draft standard in its current form.
- **`Headers.IETF`** – `RateLimit-Remaining`, `-Limit`, `-Reset`, the draft's earlier form.
- **`Headers.left(...)`** – its own names (below).
- **`Headers.NONE`** (default) – nothing: Steward counts each call itself.

Name the headers for the **day's or month's** allowance, not a per-minute limit's ([Rate limits](#rate-limits)).

#### Its own header names

Name each one it sends; every part is optional:

```java
public Headers headers() {
    return Headers.left("x-calls-left")                                   // what's left
            .withLimit("x-calls-limit")                                   // the limit
            .withUsed("x-calls-used")                                     // or what's used: limit = left + used
            .withReset("x-calls-reset", Headers.Reset.EPOCH_SECONDS)      // when it starts again
            .withCost("x-call-cost");                                     // what this one call cost
}
```

`Headers.Reset` is `EPOCH_SECONDS`, `SECONDS_FROM_NOW` or `ISO_8601`. An API that reports what's left and used, but
not the limit (The Odds API), names both: the limit is the two added up.

#### Not in a header

Some APIs say what's left in the answer's body instead. The interceptor can't see the body, so pass the numbers on
yourself; Steward treats them exactly like headers:

```java
Fixtures f = scores.get().uri("/fixtures/{league}", "PL").retrieve().body(Fixtures.class);
steward.said("scores-api", f.rateLimit().remaining(), f.rateLimit().limit(), f.rateLimit().resetsAt());
```

An API that says nothing in its answers can still have a usage endpoint ([Configuration](#configuration)), or
Steward counts the calls itself.

### Connect your HTTP client

Add Steward to your `RestClient` once. It watches the calls **your app makes** (not calls coming in to it): every
request is checked before it's sent, and every answer is read after.

```java
RestClient scores = restClientBuilder
        .requestInterceptor(new AllowanceInterceptor(steward, "scores-api", 1))   // 1 call each
        .build();

scores.get().uri("/fixtures/{league}", "PL").retrieve().body(Fixtures.class);   // checked, sent, counted
```

Using Java's own `HttpClient`, or another client? See [Other clients](#other-clients). (Steward 0.1 called this
`StewardGuard`; that name still works until 1.0.)

### Handle a refused call

A refused call throws `Steward.Refused` (an `IllegalStateException`) where your code made it, before anything is
sent. Its message says why, and `retryAfter()` says when it could go (the reset, or the next free slot):

```
1 call needed, 0 left (50 kept spare) until it resets
```

- **In a web request** – nothing to write. Steward answers `503 Service Unavailable`, with the reason as a Problem
  Detail (RFC 9457) and a `Retry-After`, so the page can show it. A handler of your own for `Steward.Refused` (or
  `IllegalStateException`) wins.
- **In a background job** – catch it, and log it or try again after `retryAfter()`.

```
HTTP/1.1 503 Service Unavailable
Retry-After: 3600
Content-Type: application/problem+json

{"type": "about:blank", "title": "Service Unavailable", "status": 503, "detail": "1 call needed, 0 left (50 kept spare) until it resets"}
```

### Other clients

Anything that isn't a `RestClient`:

- **Java's own `HttpClient`** (`java.net.http`) – wrap it once. It's still an `HttpClient`, and every request is
  checked and counted, `sendAsync` too.
- **Any other client** (a vendor's SDK, `WebClient`, Jersey, OkHttp) – wrap each call in `spend`.

```java
HttpClient scores = new AllowanceHttpClient(HttpClient.newHttpClient(), steward, "scores-api", 1);   // 1 call each
scores.send(request, BodyHandlers.ofString());                            // checked, sent, counted

Fixtures f = steward.spend("scores-api", 1, () -> sdk.fixtures("PL"));    // GET /fixtures/PL: checked, run, counted
```

### Any method: @Spends

Put `@Spends` on a Spring bean's method, and every call to it is checked and counted, as the HTTP client is. It works
on a repository, an email sender, an AI client. A call that throws spends nothing.

```java
@Spends(resource = "scores-api", cost = 1)
public Fixtures fixtures(String league) { ... }
```

### Databases, AI tokens and more

Anything with a limit and a period fits: a free database plan's reads, an AI model's tokens a month, emails a day,
even money ("£10 a month", in pence). The limit can be the provider's, or one you set yourself on something that has
none. Here, a free database plan that allows 50,000 row reads a day:

```java
@Component
class DatabaseAllowance implements Allowance {
    public String resource() { return "football-db"; }
    public String label()  { return "Free database plan"; }
    public String unit()   { return "reads"; }
    public long limit()    { return 50_000; }
    public Period period() { return Period.DAY; }
}

List<Result> results = steward.spend("football-db", 100, () -> repo.results(team), List::size);   // the rows read
```

The cost can come from the answer, as here: at most 100 is checked before it runs, and the rows read are counted.
Priorities, actions, learnt costs and caching all work the same as for an API.

### Without Spring

In plain Java, Dropwizard, Quarkus or any other Java app, Steward's Spring dependencies are optional, so you get none
of them, and nothing is made for you. The same three steps, wired by hand, once, kept for the app's life:

```java
JdbcAllowanceStore saved = new JdbcAllowanceStore(dataSource);   // where the count is kept: any DataSource,
saved.createTable();                                              //   or new MemoryAllowanceStore()
Steward steward = new Steward(List.of(new ScoresAllowance()), saved);   // your allowances, without @Component

HttpClient scores = new AllowanceHttpClient(HttpClient.newHttpClient(), steward, "scores-api", 1);   // 1 call each
```

A refused call still throws `Steward.Refused`, and everything in [Usage](#usage) works the same. Only Spring Boot apps
get:

- **Allowances in `application.yaml`**
- **`@Spends`**
- **The 503** for a refused call
- **The Actuator endpoint**

Metrics work with any Micrometer registry ([Metrics](#metrics)).

## Usage

One part per feature, in the order of the list on the first page. The numbers are the football app part way
through a day: 952 of its 1,000 calls left, 50 of them kept spare.

### Priorities

Run work at a priority, and when a limit runs low the less important work stops first: the live score someone is
watching goes on, a backfill of last season's results waits.

```java
Steward.at(Priority.ESSENTIAL, () -> liveScore(matchId));    // GET /matches/{id}/live: may spend the 50 kept spare
Steward.at(Priority.OPTIONAL, () -> loadLastSeason("PL"));   // GET /results pages: stops once 30% is left
```

Every call made inside `Steward.at(...)`, however deep in your code, is checked at that priority. Calls outside it
are `NORMAL`.

- **`ESSENTIAL`** – goes while anything's left, the reserve too. The live score of the match being watched.
- **`NORMAL`** (default) – goes while more than the reserve is left. This week's fixtures.
- **`OPTIONAL`** – goes while more than 30% is left. Last season's results, as a one-off backfill.

With 1,000 a day, 50 kept spare and optional work stopping at 30%, each priority may spend down to its own line:

```mermaid
flowchart LR
    A["1,000 left"] -->|optional work stops at 300| B["300 left"]
    B -->|normal work stops at 50| C["50 left: the reserve"]
    C -->|only essential work| D["0 left"]
```

At 0 Steward stops, even for essential work. It doesn't send calls and wait for the API to refuse them, because some
APIs don't refuse past their free amount: they bill for it (Google Maps Platform, for one). The reserve and the 30%
are set per allowance (`reserve()`, `optionalFloor()`: [Configuration](#configuration)).

### Allowance tracking

What's been spent, what's left and when it starts again: for a settings page, a status bar or a usage box.

```java
Steward.Now now = steward.now("scores-api");
now.left();        // 952
now.spent();       // 48
now.available();   // 902: left less the reserve
now.resetsAt();    // 2026-12-05T00:00:00Z
now.fromApi();     // true: "left" is the API's own count, not Steward's
now.warnings();    // anything that doesn't add up (Warnings)

steward.all();     // every allowance, in the order declared
```

These are plain reads: they never call the API. Where the count comes from is in
[How calls are counted](#how-calls-are-counted), and what each warning means in [Warnings](#warnings).

### Actions

Name each kind of work once, with what it costs per unit, and Steward can price it, check it and learn what it
really costs. Most work is more than one call: a refresh across five competitions, following a match for two hours.

```java
static final Action FIXTURES    = Action.of("scores-api", "fixtures", Cost.each(1));    // 1 per competition
static final Action LAST_SEASON = Action.of("scores-api", "last season", Cost.each(1))  // 1 per page of results
        .ranged().at(Priority.OPTIONAL);                                               // up to that many
static final Action LIVE_MATCH  = Action.of("scores-api", "live match", Cost.each(2))   // 2 per refresh: /live, /stats
        .stepByStep();
```

You choose the unit: a competition, a page, a refresh.

- **`Cost.fixed(2)`, `Cost.each(1)`, `Cost.each(1).plus(2)`** – 2 calls; 1 per unit; 2 plus 1 per unit.
- **`.ranged()`** – the units are the most: "up to 40 calls".
- **All-or-nothing** (default) – refused before it starts unless its most fits.
- **`.stepByStep()`** – each call checked; it stops when the next won't fit.
- **`.at(priority)`** – the priority it runs at (default `NORMAL`).

### Estimates

What work will cost before it runs, and whether it fits: for a button's label, or a job's check.

```java
int refreshes = 120 / 2;               // a 2-hour match, one refresh every 2 minutes: 60 refreshes (2 calls each)
String settings = "refresh 120 s";     // what the cost depends on: refreshing every 60 s would cost more

steward.estimate(FIXTURES, 5, null).text();                   // "5 calls · 902 left"
steward.estimate(LAST_SEASON, 40, null).text();               // "up to 40 calls · 652 left" (optional: above 30%)
steward.estimate(LIVE_MATCH, refreshes, settings).text();     // "about 132 calls · 902 left"
```

- **Units** – how many: here 60 refreshes, spread over the match, not 60 calls at once.
- **Settings label** – any text naming the settings the cost depends on, or `null`.
- **"Up to"** – a ranged action, at its most. **"About"** – a learnt cost ([Learnt costs](#learnt-costs)).
- **Doesn't fit** – it reads "1000 calls needed, 902 left until it resets", and `estimate(...).fits()` is `false`.

For a single cost with no action: `steward.estimate("scores-api", 12).text()` gives "12 calls · 902 left".

#### How many more fit

For a line like "you can watch about 6 more matches today": what's left at the action's priority, divided by what
one run costs (the learnt cost once there is one).

```java
steward.room(LIVE_MATCH, refreshes, settings).text();         // "about 6 more (132 calls each, 902 left)"
steward.room(LIVE_MATCH, refreshes, settings).times();        // 6
```

#### A day's work

Before starting several jobs, check they all fit together:

```java
steward.plan("scores-api")
        .add(FIXTURES, 5).add(LAST_SEASON, 40)
        .add(LIVE_MATCH, refreshes, settings).add(LIVE_MATCH, refreshes, settings)
        .total().text();   // "309 calls · fits · 593 to spare"
```

### Ask first

Before costly work a person starts (a button, a page), ask them first, and offer something smaller if the whole job
won't fit. Steward says whether to ask, why, and the choices; showing them is your app's job.

```java
Offer offer = steward.offer(LIVE_MATCH, refreshes, settings);
offer.ask();       // true
offer.why();       // "about 132 calls is 15% of the 902 left"
offer.choices();   // "about 132 calls · 902 left"
                   // "Not now: starts again at 00:00 UTC"
```

It asks when:

- **It doesn't fit** – at the work's priority.
- **It crosses a line** – it would spend the reserve, or take what's left below where optional work stops.
- **It costs a lot** – more than 10% of what's left (`askAbove()`; 0 asks every time).

Otherwise `ask()` is false, and the one choice is all of it. The choices:

- **`ALL`** – when it fits: "about 132 calls · 902 left".
- **`WHAT_FITS`** – when an "up to" or step-by-step action doesn't fit whole: "20 of the 40 · 20 calls". For a plan,
  its parts in order (optional ones last), cutting down the one that can be: "902 calls · squads 302 of the 500".
- **`IMPORTANT_ONLY`** – when a plan doesn't fit, but does without its optional work (`plan.offer()`): "Only the
  important parts: 137 calls".
- **`NOT_NOW`** – always: "Not now: starts again at 00:00 UTC".

Each choice has its `units()` (or a plan's `items()`) to run. An offer holds nothing: whatever the person picks is
checked again when it runs, so if other work spent the calls meanwhile, the run is refused with its reason.

In a web app, that's two requests: one for the offer, one to run the choice.

```java
@GetMapping("/api/matches/{id}/follow/offer")       // the pop-up: why, and the choices
Offer offer(@PathVariable long id) {
    return steward.offer(LIVE_MATCH, refreshes, settings);
}

@PostMapping("/api/matches/{id}/follow")            // the person chose: run it
Match follow(@PathVariable long id, @RequestParam long units) {
    return steward.run(LIVE_MATCH, units, settings, () -> followMatch(id, units)).result();
}
```

### What work calls

When a person wants to see what makes up a cost ("42 calls per squads refresh"), list the calls your work would make.
Only your app knows them; Steward answers the rest: the action's priority, the unit, how many are due, their order and
what the due ones cost. Showing it is your app's job.

```java
Breakdown squads = Breakdown.of(SQUADS, () -> teams.playingSoon().stream()
        .map(t -> new Breakdown.Call(t.name() + " · squad", "players and their season stats", t.nextGameDay(),
                t.squadIsOld(), t.squadIsOld() ? null : "saved after their last game"))
        .toList());

Breakdown.Answer a = squads.answer(steward);
a.priority();   // NORMAL
a.due();        // 2 (of a.total(): 3)
a.cost();       // "up to 2 calls"
a.calls();      // Brentford · squad (not due: saved after their last game), 1. Peterborough · squad, 2. Oxford · squad
```

- **In order** – list the calls in the order your work makes them. The due ones are numbered from 1 in that order,
  which is the order What Fits cuts them in.
- **Due or not** – a call that isn't due (what's saved is still current) is listed but not counted; say why with its
  last argument, or leave it null.
- **Nothing spent** – answering makes no calls and holds nothing.

Declared as a Spring bean, a breakdown is also on the [Actuator endpoint](#actuator-endpoint) at
`/actuator/steward/{resource}/{action}`.

### Runs

Run work through Steward, so every call inside counts towards it and its real cost is learnt.

```java
Steward.Ran<Match> ran = steward.run(LIVE_MATCH, refreshes, settings, () -> followMatch(id));
ran.spent();     // 129
ran.stopped();   // null, or "Stopped: 1 call needed, 0 left (50 kept spare) until it resets"
```

- **All-or-nothing** – refused before it starts unless its most fits.
- **Step-by-step** – stops part way when the next call won't fit, and `stopped()` says why.

Only runs that finish are learnt from.

### Learnt costs

What work really costs, learnt from its runs, for work that can't be costed in advance. A live match is 2 calls a
refresh (`/live` and `/stats`), but each goal, card or substitution needs one more (`/events/{n}`), and nobody knows
how many there will be.

```java
steward.likely(LIVE_MATCH, refreshes, settings);   // 132: the average of recent runs
steward.most(LIVE_MATCH, refreshes, settings);     // 141: the highest, for a cautious "does a busy one fit?"
```

Steward learns from the runs it has seen under the same settings label; you only read the result:

| | Calls it really made | Estimate for the next match |
|---|---|---|
| Before any match | | **120**: the declared cost, 2 × 60 refreshes |
| Match 1 (9 goals, cards and subs) | 129 | 120: fewer than 3 runs, still the declared cost |
| Match 2 (21) | 141 | 120 |
| Match 3 (6) | 126 | **about 132**: the average of 129, 141 and 126 |
| Match 11 on | | the average of the last 10 matches |

- **New settings** – change them (refresh every 60 s, a new label) and it starts again from the declared cost.
- **An estimate, never a promise** – a busy match costs more than the average, a quiet one less. The calls *left* are
  exact; what work *will* cost is not. That's why the lines say "about", and why the reserve exists.
- **Only estimates change** – never a limit, the reserve or your settings.
- **Known costs need no learning** – 5 competitions = 5 calls: give it its exact units.

### Spare capacity

Background work that only needs to run when the calls are there (refreshing data nobody asked for yet, backfilling)
can ask whether now is a good time:

```java
Steward.Affordable a = steward.affordable("scores-api", 40, Priority.OPTIONAL);
if (a.yes()) loadLastSeason("PL");                // plenty left: go ahead
if (a.useItOrLoseIt()) refreshSquads();           // lots unused, and the reset is near
```

- **`yes()`** – there's plenty left at that priority.
- **`useItOrLoseIt()`** – lots is unused and the reset is near: it would go to waste anyway.

### Caching

The cheapest call is the one you don't make. Your cache sits in front of Steward: a call it answers never reaches
Steward or the API, so it costs nothing.

```mermaid
flowchart LR
    A[Your code] --> C{"In your cache?"}
    C -->|yes| R[The saved answer: no call]
    C -->|no| S{"Steward: enough left?"}
    S -->|yes| API[The API: counted] --> K[Saved in the cache]
    S -->|no| X[Refused, with the reason]
```

Where to keep what you fetch is your app's choice; Steward works with any of these:

| | Survives a restart | In the example |
|---|---|---|
| Spring's `@Cacheable`, in memory | No | this week's fixtures, for an hour |
| `@Cacheable` with Redis ([Spring Boot's caching docs](https://docs.spring.io/spring-boot/reference/io/caching.html)) | Yes | the same, shared by several copies of the app |
| Your own database tables | Yes | past seasons' results: they never change |

With `@Cacheable` (and `@EnableCaching` once), a repeated call with the same arguments gets the saved answer:

```java
@Cacheable("fixtures")
public Fixtures fixtures(String league) {
    return scores.get().uri("/fixtures/{league}", league).retrieve().body(Fixtures.class);   // counted by Steward
}
```

For data that never changes, keep it in your own table and only fetch what isn't there:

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

### Usage level

To show a person how heavy their settings are on an allowance ("High Usage"), give Steward what one run costs and your
own bands, in runs per period. Steward answers the level and a line; the words and colours are yours.

```java
Level l = steward.level("odds-api", 23, Level.Bands.of(60, 25));   // a followed match: 23 credits
l.kind();    // HIGH (60 or more a month is LOW, 25 or more MEDIUM, fewer HIGH)
l.times();   // 21
l.text();    // "about 21 a month at 23 credits each"

steward.level(FOLLOWED_MATCH, refreshes, settings, Level.Bands.of(10, 5));   // at a run's likely cost
```

- **A run that costs nothing** is LOW.
- **Inside `Steward.as`** on a pooled allowance with a per-user limit, it's the person's limit that's covered.

To know whether an allowance will last the period, `steward.forecast("odds-api")` gives when it would run out at the
rate spent so far (`runsOutAt`, null when it lasts or it's too early to tell) and what the period would spend in all.
The same shows as a [warning](#warnings) once it's heading for empty.

### Pooled allowances

When one paid key serves everyone (a hosted app), mark its allowance pooled, give each person a ceiling if you want
one, and run each person's work as theirs. Work outside `as` (scheduled fetches, data everyone reads) is the pool's.

```yaml
steward:
  allowances:
    scores-api:
      limit: 100000
      period: month
      mode: pooled             # default: individual (one person's or one app's own key)
      per-user-limit: 50       # optional: each person's ceiling...
      per-user-period: day     # ...a day
```

```java
Steward.as("user-42", () -> scores.refresh(league));   // counts towards the pool and user-42

Steward.Share s = steward.share("scores-api", "user-42");
s.left();        // 10 (of their 50 today)
s.available();   // 6: the pool can only give 6 now, so that's what they can do
```

- **A ceiling, not a ration** – a person can never use more than the pool can give: what's available inside `as` (and
  so every check, offer, What Fits and breakdown) is the smaller of what's left of their limit and what the pool can
  give.
- **Refusals say which** – "Your share: 50 of 50 calls used today, resets 00:00 UTC", or the pool's usual line.
- **Signed-in users** – in a Spring web app, `steward.pooled.user-from-principal: true` runs each request as its
  signed-in user (the principal's name). Pass an id, never personal data: it's kept in `steward_share`.
- **Only need "N a day each"?** That's a table and a check; you may not need Steward for it. Pooled allowances earn
  their place for keeping the pool in step with the API, priorities across people, and every answer being per person.

Work that mustn't stop half way can hold its likely cost while it runs, so other work can't take it:

```java
static final Action GAME = Action.of("odds-api", "followed game", Cost.each(1)).stepByStep().reserved();

steward.run(GAME, windows, settings, () -> follow(match));   // holds its likely cost; what's unspent is released at the end
```

## How calls are counted

Steward keeps its count right on its own. Read this when the numbers look wrong, or before you rely on an API that
doesn't send usage headers.

### Where "left" comes from

Steward takes what's left from the best source it has:

- **Usage headers** (the example sends them) – every answer says what's left, and Steward keeps that number, whatever
  the API charged for the call. After each call, Steward's count is the API's.
- **No headers** – Steward counts each call itself, from the declared cost and `charges()` (below). That's a guess at
  how the API counts, and it can drift ([When the count can drift](#when-the-count-can-drift)).
- **The usage check** (`usage()`, the example's `GET /usage`) – puts it right.

Steward asks the usage check:

- **At start-up** – when it keeps its count in memory and doesn't know.
- **When the API refuses a call.**
- **Before a decision** (a call, an estimate, how many more fit, spare capacity, a plan) – once the API's own number
  is older than `recheckAfter()`: 15 minutes by default.

It never asks for a plain read (`now`, `all`, `available`), or while answers keep bringing the API's number. If the
API bills past its free amount rather than refusing, make `recheckAfter()` a minute or two, as long as its usage check
is free.

The limit you declare works the same way: it's the fallback until the API says its own, in its headers or its usage
check. Buy a bigger plan, and Steward follows the API.

### Which answers cost

If the API says what a call cost (in its headers), Steward uses that. If not, every answer counts as the declared
cost, unless you say which answers are free:

```java
public Charges charges() { return Charges.NOT_FOR_EMPTY; }
```

- **`ALWAYS`** (default) – every answer costs.
- **`NOT_FOR_ERRORS`** – errors (4xx, 5xx) are free.
- **`NOT_FOR_EMPTY`** – empty answers (204, or no body) are free.
- **`ONLY_WITH_DATA`** – errors and empty answers are free.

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

1. **From the refusal's usage headers** – if it has them.
2. **Else from the usage check** – if there is one.
3. **Else by sending nothing** – until the refusal's `Retry-After`, or the reset.

Which answers mean "used up" is the allowance's to say. By default it's a `429` whose `Retry-After` is more than a
minute away (a shorter one is a [rate limit](#rate-limits)'s). An API that says it differently names it:

```java
public boolean usedUp(int status, Long retryAfterSeconds) { return status == 401; }   // The Odds API's way
```

### A jump in the count

When the API's count falls well beyond what Steward counted since its last answer (more than 10, or 5% of the
limit), Steward warns and logs it:

```
The API's count fell 100 more than our 1 call since its last answer: is another app using this key?
```

The usual cause is the same key in another program: a laptop and a server, a test script, a colleague. Give each its
own key if the API allows.

## Rate limits

Some APIs limit speed as well as the total: 1,000 a day **and** 10 a minute. Declare it:

```java
public Pace pace() { return Pace.perMinute(10); }   // default: none
```

A call past the pace waits for the next free slot, up to a minute. One that would wait longer is refused:

```
Too fast: 10 calls a minute, the next can go in 40 s
```

- **Shorter waits** – `Pace.perMinute(10).waitingAtMost(Duration.ofSeconds(5))`.
- **Per second** – `Pace.perSecond(2)`.

It's a simple window, for one app. For bursts, several windows or retries, use a rate limiter such as Bucket4j
beside Steward.

## Storage

Where Steward keeps its count of what's been spent:

- **[In your database](#in-your-database)** – survives a restart. The default when the app has one.
- **[In memory](#in-memory)** – nothing to set up, but a restart forgets.
- **[Somewhere else](#somewhere-else)** – Redis, a file, another service.

In a Spring Boot app, pick with `steward.store`. Without Spring, pass the store to `new Steward(...)`.

### In your database

```yaml
steward:
  store: database
```

Steward makes its tables itself at start-up, if they aren't there:

- **`steward_allowance`** – one row per allowance.
- **`steward_run`** – what each run of an action cost, for learnt costs.
- **`steward_share`** – each person's spend on a pooled allowance this period (an id the app passes, not personal data).
- **`steward_period`** – each period as it ended (spent, refused, when it ran out), for the "keeps running out" warning.

They're in `steward/schema.sql`, in the jar. The SQL is plain (no database-specific upserts) and tested on SQLite. The
schema uses `TEXT` and `INTEGER`, which SQLite and PostgreSQL accept. On a database that wants other types (MySQL,
Oracle), make the tables with [your own migrations](#your-own-migrations-flyway-liquibase).

### In memory

```yaml
steward:
  store: memory
```

A restart forgets what was spent, so:

- **Steward catches up** from the API's next answer, or at start-up if the API has a usage check.
- **Until then, optional work waits.** Normal and essential work go on.

An API that says nothing about what's left is safest in the database.

### Somewhere else

Implement `AllowanceStore` (read and write a row per allowance, record and read runs) and make it a bean.
`MemoryAllowanceStore` is a short example to start from.

### Your own migrations (Flyway, Liquibase)

Steward makes its tables itself; it doesn't use Flyway or Liquibase. This is only for an app whose own migrations
must be the only thing that changes its database:

1. **Copy** – `steward/schema.sql` from the jar into a migration: `src/main/resources/db/migration/V7__steward.sql`.
2. **Turn Steward's off** – so it doesn't make them:

   ```yaml
   steward:
     create-tables: false
   ```

3. **Test it** – a test that fails if a new Steward adds to its tables, so an upgrade can't slip by:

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

When the test fails, add a migration with what's new (`V8__steward_more.sql`) and compare both. Steward only ever adds
tables or columns; it never changes or removes them.

## Monitoring

To watch the allowances from outside the app: on a dashboard, with alerts, or from an admin tool.

### Metrics

Each allowance becomes Micrometer meters tagged with its `resource`, ready for a dashboard and alerts. Spring Boot
sets them up; without it, bind them yourself: `new StewardMetrics(steward).bindTo(registry)`.

- **`steward.left`, `steward.spent`, `steward.limit`** – this period.
- **`steward.available`** (tag `priority`) – what work at each priority may still spend.
- **`steward.refused`** – calls refused: too little left, or too fast.
- **`steward.warnings`** – how many warnings there are now.

### Actuator endpoint

In an app with Spring Boot Actuator, `/actuator/steward` shows every allowance now, `/actuator/steward/{resource}`
one, and `/actuator/steward/{resource}/{action}` the calls of an action your app declared a `Breakdown` bean for
([What work calls](#what-work-calls); 404 when there's none). It's read-only, and like any Actuator endpoint it's only served once you expose it:

```yaml
management:
  endpoints:
    web:
      exposure:
        include: steward
```

## Testing

So your app's tests never call a real API, keep the count in memory and turn the start-up check off:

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

## Reference

What to look up: every option, every warning, what Steward doesn't do, and projects that use it.

### Configuration

Every option in one place: each allowance's, as a class or in `application.yaml`, then the app's.

#### Each allowance

An allowance is a class of yours (a bean, in a Spring app) that implements `Allowance` and overrides what it needs.
Only `resource`, `limit` and `period` are required; the rest have defaults. Here's the Football Scores API with every
method, so you can see them all; in practice you'd leave out the ones marked default:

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
    public double askAbove()       { return 0.1; }                       // default: ask before 10% of what's left
    public long usageCost()        { return 0; }                         // default: GET /usage is free
    public Mode mode()             { return Mode.INDIVIDUAL; }           // default: this app's own key (POOLED: shared)
    public PerUser perUser()       { return null; }                      // default: none (pooled: e.g. new PerUser(50, Period.DAY))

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

The same allowance can go in `application.yaml` instead, with no class ([below](#in-applicationyaml)).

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
| `usage()` | how to ask the API's own count, if it has a usage endpoint ([Where "left" comes from](#where-left-comes-from)) | none |
| `recheckAfter()` | how old the API's number may get before the usage check is asked again | 15 minutes |
| `askAbove()` | ask the person before work costing more than this share of what's left ([Ask first](#ask-first)) | 0.1 (10%) |
| `usageCost()` | what one usage check costs, counted each time | 0 |
| `mode()` | `INDIVIDUAL` (one person's or app's key) or `POOLED` (one key for everyone: [Pooled allowances](#pooled-allowances)) | `INDIVIDUAL` |
| `perUser()` | pooled: each person's ceiling and its period, e.g. 50 a day | none |
| `usedUp(status, retryAfter)` | which answers mean the API refused a call as used up ([When the API refuses a call](#when-the-api-refuses-a-call)) | a 429 with `Retry-After` over a minute |

#### In application.yaml

A simple allowance needs no class. Under `steward.allowances`, by its name; here's the one above, every option shown:

```yaml
steward:
  allowances:
    scores-api:
      label: Football Scores API
      unit: calls
      limit: 1000              # required: the fallback until the API says its own
      period: day              # required: day or month
      reserve: 50
      optional-floor: 0.3
      headers: x-ratelimit     # or ietf, ietf-structured, none
      charges: not-for-errors  # or always, not-for-empty, only-with-data
      pace: 10/minute          # or 2/second
      recheck-after: 15m
      ask-above: 0.1           # 0: ask the person every time
      mode: individual         # or pooled
      per-user-limit: 50       # pooled only: each person's ceiling...
      per-user-period: day     # ...and how often it starts again (default: the allowance's period)
```

Instead of `headers`, an API's own header names: `left-header`, `limit-header`, `used-header`, `cost-header`. The
usage check and `usedUp` need code, so an allowance with them is a bean. A name declared both ways stops the app at
start-up.

#### The app

In `application.yaml`, how the `Steward` bean is made (Spring Boot only):

| Property | What it does | Default |
|---|---|---|
| `steward.store` | `database` or `memory` ([Storage](#storage)) | the database, if there is one |
| `steward.create-tables` | `false`: your own migrations make its tables | `true` |
| `steward.catch-up-on-start` | ask each API's `usage()` at start-up; `false` in tests | `true` |
| `steward.pooled.user-from-principal` | run each web request as its signed-in user (pooled allowances) | `false` |

### Warnings

Steward compares its own count with what the API says. When something doesn't add up, it adds a **warning**: a
sentence for a person, saying what looks wrong. Warnings never block a call; they're there so you can fix the cause.

Where to see them:

- **In code** – `steward.now("scores-api").warnings()`.
- **Actuator** – `/actuator/steward`.
- **Metrics** – the `steward.warnings` meter.
- **[Quartermaster](https://github.com/clockworkcastle/quartermaster)** – under each API's usage bar.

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
| "At this rate it runs out around 24 Dec, 7 days before it resets." | spending faster than the allowance lasts (once a tenth of the period has gone) | spend less, or a bigger plan |
| "Ran out on 4 of the last 7 days (around 18:10): about 1,400 calls a day would cover what was asked for." | the allowance keeps running out (3 or more of the last 7 periods) | a plan of about that size, or less work; it counts what was refused, so it may be a little low |

### Limitations

Where Steward falls short, and what to do about it:

- **Used up, then upgraded** – if the free allowance runs out and you then buy a bigger plan, Steward has 0 left and
  sends nothing, so no answer comes back with the new numbers. It catches up when the period resets, or sooner if the
  API has a usage check (asked again once its number is 15 minutes old).
- **An API that never says its limit** – in its headers or a usage check. Then the limit you declare is all Steward
  knows. Don't hard-code it: put it in `application.yaml` (`steward.allowances.<name>.limit`) or let your app's
  settings change it, so a user who upgrades can say so.
- **Several apps on one key** – each keeps its own count. With usage headers they stay close to the API's count,
  since every answer brings it; without them, each only counts its own calls. Priorities apply within one app, not
  across them. Give each app its own key where the API allows.
- **Spring Boot gets the most** – in other Java apps, allowances are declared in code, a client other than Java's
  `HttpClient` is wrapped call by call (`spend`), and there's no Actuator endpoint
  ([Without Spring](#without-spring)).

For what Steward deliberately doesn't do, see [What it isn't](#what-it-isnt).

### Example projects

Real projects that use Steward:

- **[Sports Betting Assistant](https://github.com/Freid001/sports-betting-assistant)** – two free tiers (500 credits a
  month, 1,000 calls a day): bet-window odds first, live matches' costs learnt.

Using Steward? Open a pull request to add your project.

---

Rules: `CLAUDE.md`. What it must do: `openspec/specs/`. MIT licence.
