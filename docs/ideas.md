# Ideas for later

Not planned yet: noted so they aren't lost. Each becomes an OpenSpec change when it's wanted.

## Guard our own API (inbound allowances)

Today Steward guards calls going **out** to other APIs. The same idea pointed **in**: limit how often callers may use
an app's own endpoints, e.g. "each API key: 1,000 calls a day to /api/forecast/**".

- A Spring filter or interceptor that matches a request to an allowance (by path, and by caller: an API key or user),
  counts it and refuses it when it's used up.
- Answers `429 Too Many Requests` with `X-RateLimit-Limit`, `X-RateLimit-Remaining` and `X-RateLimit-Reset`.
- Allowances per caller (plans: free 1,000 a day, paid 100,000), and the usage records to bill from (the "charge by
  usage" case).
- Rates (5 a second) stay with Bucket4j beside it; Steward keeps the budget.
- Not for a local single-user app (its only caller is the browser): for an API others call.
- It's each caller's allowance, not protection from floods (DoS): that stays with a gateway, a firewall or a rate
  limiter in front.

## Wait out a 429's Retry-After

After a `429 Too Many Requests`, hold optional work on that API until the time its `Retry-After` gives, so an app
doesn't spend its retries on a wall. Normal and essential work would still go (and fail fast) as now.


## Not just APIs: more readers

`@Spends` now guards any method, and `usage()` reads a provider's own count. Still to come: ready-made readers for
providers that report usage in other ways (a database's usage API, an AI provider's token counts in its answers).

## More Java apps

0.2 runs without Spring (`JdbcAllowanceStore`, `AllowanceHttpClient`). Still to come, if apps ask: a Jersey
`ClientRequestFilter` (Dropwizard) and an OkHttp interceptor, so their calls are counted without wrapping each one;
and, if the optional Spring jars confuse, two jars: `steward-core` and a Spring Boot starter.

## What used what

A breakdown of the day's spend by action ("live matches 96, fixtures 5, last season 40"), from the runs Steward
already records: in `now(...)`, the Actuator endpoint and the betting app's planned `GET /api/calls`.
Calls made outside any declared action (code nobody declared) belong in it too, as their own line ("12 calls outside
any declared action"), so every call is accounted for.

## Two ways an app uses a key: its own, or shared

**Done in 0.5:** the modes (Individual / Pooled), `Steward.as`, the per-user limit as a ceiling, "available to you"
(`steward.share`) and reservations (`Action.reserved()`). Still ideas: fair share, tiers, borrowing, pacing and charging
shared fetches explicitly. The owner's warnings and the usage level are 0.6.

Steward does the same jobs either way (plan, break down, protect, count); what changes is whose allowance it works
against. A setting per allowance would pick the mode.

```yaml
steward:
  allowances:
    goal-api:
      mode: individual     # each person runs the app with their own key (what Steward does today)
---
steward:
  allowances:
    goal-api:
      mode: pooled         # one system key for everyone (a hosted app)
      per-user-limit: 1000 # a day; optional, pooled only: a ceiling, not a ration
      shares:
        rule: fair         # fixed | fair | tiers
        borrow: true       # over your share while the pool has plenty
        shared-work: pool  # scheduled fetches charged to the pool
```

- **Individual** (local apps, bring your own key): Steward protects one person's small allowance. Normal for apps people
  download and run; each person is the vendor's customer, and the vendor's free terms are kept.
- **Pooled** (hosted apps; "pooled" as in a pooled data plan: one allowance everyone draws from): one paid plan (usually a commercial one: free plans tend to forbid serving one key's
  data to many people) for everyone. Affordable because data the same for everyone is fetched once and read by all.

### What Steward answers, what the UI shows

Steward gives values; the app's template (Quartermaster) picks the words and colours.

- **The mode:** `INDIVIDUAL` or `POOLED` in each allowance's usage answer (shown e.g. as "Mode: Individual" / "Mode:
  Pooled", with an ⓘ line: "Individual: this API key is yours alone." / "Pooled: one key shared by everyone, with your
  share shown separately.").
- **Both numbers in pooled mode:** the pool's (limit, spent, left, reset) and, with a per-user limit, the user's share.
- **Available to you:** what the user can actually do now = the smaller of what's left of their share and what the
  pool can still give (after shared work and reservations). A per-user limit is a ceiling; it can't hand out what the
  pool doesn't have (10 left of your share, 6 free in the pool: 6). The UI shows this number, never the share alone
  and never its own arithmetic.
- **The usage level** (Low / Medium / High, see below): for the pool in the owner's view, for the user's share in
  theirs.

### How a shared key works in practice

- **The server fetches on a timetable, not on clicks:** fixtures every 6 hours, odds before kick-off, live stats while
  someone is watching. It saves the answers; every user reads the saved data at no cost. Ten people on one match page
  is zero calls.
- **A click asks the server, it doesn't call the API:** "follow this game" adds it to the timetable if it isn't there
  (three people following it: still once). Only one-off work for one person (a lookup nobody else needed) is charged
  to that person.
- **Steward's main job here is the timetable, not slicing:** before each scheduled fetch, does it fit the pool; when
  it's tight, what gives way first (optional history, then extras, keeping live essentials). See "When to refresh".

### Shares (per-user limits)

- **Who each call is for:** beside `Steward.at(priority, ...)`, `Steward.as("user-42", ...)` (or a web filter that sets
  it from the signed-in user). Calls inside count against that user and the pool.
- **Two levels:** the pool is the real allowance (the API's headers keep it right, as now); each user's share is
  Steward's own count inside it, saved per user.
- **Never total ÷ registered users:** 100 calls and 2,000 users is not half a call each.
  - Shared work (what everyone reads) is paid from the pool first, before any split.
  - Only people asking now share what's left (3 people asking this hour share it, not the 2,000).
  - A share too small to do the work is no share: the answer is the usual offer (what fits, or not now), never a
    fraction.
  - A per-user limit is a ceiling against one person using most of the pool for things only they want, not a ration.
- **Rules** (config): fixed (up to N a day each), fair share (what's left split between the people using it now),
  tiers (free 50, paid 1,000), borrowing (over your share while the pool has plenty; first refused when it's low).
  Priorities still apply on top.
- **Answers per user:** offers, What Fits, breakdowns and refusals say "you've used 40 of your 50 today · the pool has
  62,000 left", and a refusal says whether it was the share or the pool.
- **Shared fetches charged to the pool,** not to whoever happened to trigger them.
- **Honest about when it's worth it:** "N a day each" alone is a table and a check: apps should write that
  themselves (the README can say so). The library earns its place for keeping the pool in step with the vendor,
  concurrency (two requests both seeing 999), priorities across users, fair share and borrowing, and every answer
  working per user.

### Two games, credits for one

100 credits left, enough for one game. Anna follows game 1; Ben then asks for game 2. The rule is a setting:

1. **First come:** game 1 holds its credits; Ben gets an offer, not an error: "not enough left for a full game ·
   prices at HT only (5 credits) · score and stats only · not now: resets on the 1st".
2. **Split:** both games, each with less (fewer bet windows, slower refreshes): What Fits across both.
3. **Priority:** paying users, the game more people watch, or essential work wins.
4. **Shared is free:** "game 1 is already followed: watch it at no cost?"

### Reservations

Today an offer holds nothing and the choice is checked again when it runs. With a shared pool, work that has started
(a followed game) needs its expected cost held until it ends, or two people are both told yes and the second game
stops at half time. A reservation per run: set aside at the start, released (what's unspent) at the end.

### Pacing through the day

So the morning can't spend the evening's calls: spread the pool over the period ("no more than a quarter gone by
9am"), keep some back for live games, and let shares stop one heavy user draining it. An extension of the reserve and
of optional work stopping first.

### Telling the owner, not the users

Limits should be rare and graceful for users (degrade quietly first: fewer bet windows rather than a refusal; offers,
not errors; say when it resets; never stop work halfway) and visible early to whoever pays for the key:

- "At this rate the pool runs out on the 24th."
- "Ran out at 18:10 on 4 of the last 7 days: about 1,400 calls a day would cover your usage."

Running out is a fact of a fixed allowance, Steward or not. Without Steward the owner finds out from errors and
annoyed users; with it they see it coming, the important work keeps going, users get choices, and the owner gets the
evidence and a number to buy. Shared mode is worth building when an app runs on a server for many people, or another
Steward user needs it.

## How much it uses: a usage level

**Done in 0.6** (`steward.level`, with the forecast and the "keeps running out" warning).

Apps judge "Low / Medium / High usage" themselves (how many of a piece of work the allowance covers at these settings,
against thresholds). Steward could answer it: "HIGH: about 21 matches a month at 23 credits each". Data only; the
words and colours stay the app's.

## Freshness: is this due? (on hold, 6 Dec 2026)

Talked through for 0.7 and put on hold (0.7 became YAML parity; freshness takes a later version) until it's clearer. The shape so far: code declares each rule (keep for a time;
since an event the app reports, e.g. "a game finished", with a wait and a give-up), config tunes only the numbers by
name, Steward remembers when each thing was fetched and answers due or not with a reason (which breakdowns would use).
Steward still stores no data: with nothing saved, everything is simply due.

Open questions before it's built:

- Is the config (`results: wait 30m, give-up 3d`) clear enough, or should the numbers stay in code?
- Which of the betting app's rules are really "freshness" and which are schedules (live refreshes) or triggers (bet
  windows), and is the line between them obvious to someone new?
- Does it belong in Steward at all, or with the app's own saved data (Quartermaster's "last refreshed" times)?

## When to refresh

Whether saved data is stale is the app's (or its cache's) to know; whether refreshing it is worth it now is a budget
question Steward could answer: only what's due when calls are tight, ahead of time when what's left would go to waste
at the reset (as `useItOrLoseIt()` already spots), and perhaps running such refreshes itself. Steward stays a budget
library: the cache still sits in front of it.


## Warnings say "response" (small, not started)

The docs now say "response" for what an API sends back. Two warnings still say "answer": "No usage headers read in
the last 20 answers" and "…since its last answer" (`Watching`). Change their wording to match, with the tests that
check them and the Warnings table in the README.

## Reactive clients and streamed responses (not started)

`spend` counts when a call returns. A reactive `WebClient` returns its `Mono` before anything is sent, so today it
needs `.block()` inside `spend`, and a streamed AI response's token count arrives only in its last chunk.

- **Reactive:** an `ExchangeFilterFunction` for `WebClient` (the reactive twin of `AllowanceInterceptor`), and a
  `spend` for `Mono` / `Flux` that checks on subscribe and counts on completion (nothing on error or cancel).
- **Streaming:** a `spend` for a stream that checks up to a most, then counts from the last chunk (Spring AI's
  usage arrives there).

Spring WebFlux would be an optional dependency, as Spring Boot is.

## Checking estimates (not started)

Your estimated cost (`Cost.each(2)`) is a first guess; runs give the actual cost (Actual Cost). Steward has both,
so it could say when they're far apart:

```java
Steward.Check c = steward.verify(LIVE_MATCH.every(Duration.ofSeconds(120)).over(Duration.ofHours(2)));
c.estimated();   // 120: Cost.each(2) × 60 refreshes
c.actual();      // 132: what recent runs really cost
c.text();        // "Live match: estimated 120 calls, actually about 132 (10% over)"
```

And a warning once the actual cost drifts more than 25% from the estimate after enough runs: "Possibly 'live match'
costs about 132 calls a run, not 120 as estimated." The same as today's warning for a wrong per-call cost, for actions.

## Learning the cost of one

Steward learns what a whole run costs. When a run's size changes (a live refresh of 1 game or of 3), the app has to
keep the size apart itself, so the betting app's live refresh still uses the deprecated form with a settings label
("refresh 2 min, 3 games"). If Steward learnt the actual cost **per one** (a run's cost ÷ its count) and scaled it by
the count, `LIVE_REFRESH.times(games)` would do, with only the frequency kept apart. Then the old forms can go at 1.0.

## Calls whose list isn't known yet

The betting app's settings page still works out its own "from fresh" counts, because before any fixtures are saved it
can't list which squads will be due, so it counts every club in the ticked competitions ("better too high than low").
A `Calls` could say "up to N, list not known yet" (a count with no list), so such a page could use `plan().all()` too.

