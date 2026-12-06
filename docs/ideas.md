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

## Shares of a shared allowance

When one paid key serves many people (a hosted app, an AI key shared across customers), each person or team gets a
fair share of it. Probably the biggest gap for Steward as a general library: gateways (Kong, Apigee) set quotas on
calls coming in to your own API, and AI proxies set per-user token budgets but only for AI and as a separate server;
nothing small does per-user shares of an outbound budget, with priorities and offers.

- **Who each call is for:** beside `Steward.at(priority, ...)`, `Steward.as("user-42", ...)` (or a web filter that sets
  it from the signed-in user). Every guarded call inside counts against that user and the pool.
- **Two levels:** the pool is the real allowance (the API's own headers keep it right, as now); each user's share is
  Steward's own count inside it, saved per user.
- **How it's shared** (config): fixed (up to 50 a day each), fair share (what's left split between the people using
  it now), tiers (free 50 a day, paid 1,000), and borrowing (over your share while the pool has plenty; first refused
  when it runs low). Priorities still apply on top.
- **Answers per user:** offers, What Fits, breakdowns and refusals say "you've used 40 of your 50 today · the pool has
  62,000 left", and a refusal says whether it was the share or the pool.
- **Shared fetches charged to the pool:** data fetched once and read by everyone (tonight's odds) isn't charged to
  whoever happened to trigger it. This is what makes one key affordable for many people.
- Not needed for local single-user apps (one person, their own key). Worth doing when an app runs on a server for many
  people, or another Steward user needs it.

## How much it uses: a usage level

Apps judge "Low / Medium / High usage" themselves (how many of a piece of work the allowance covers at these settings,
against thresholds). Steward could answer it: "HIGH: about 21 matches a month at 23 credits each". Data only; the
words and colours stay the app's.

## When to refresh

Whether saved data is stale is the app's (or its cache's) to know; whether refreshing it is worth it now is a budget
question Steward could answer: only what's due when calls are tight, ahead of time when what's left would go to waste
at the reset (as `useItOrLoseIt()` already spots), and perhaps running such refreshes itself. Steward stays a budget
library: the cache still sits in front of it.

